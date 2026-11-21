package com.audiotube.app.ui

import android.app.Application
import android.content.ComponentName
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.audiotube.app.data.LinkParser
import com.audiotube.app.data.VideoInfo
import com.audiotube.app.data.YouTubeRepository
import com.audiotube.app.playback.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    data class PlayerUiState(
        val isLoading: Boolean = false,
        val video: VideoInfo? = null,
        val error: String? = null,
        val isPlaying: Boolean = false,
        val isBuffering: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L
    )

    private val appContext = application.applicationContext
    private val repository = YouTubeRepository()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val controllerDeferred = CompletableDeferred<MediaController>()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    private var resolveJob: Job? = null
    private var recoverJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            val currentVideo = _uiState.value.video ?: return
            val position = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            Log.w(TAG, "Playback error: ${error.errorCodeName}", error)
            // Ссылки googlevideo живут ~6 часов и привязаны к IP —
            // при 403/сетевой ошибке перезапрашиваем поток и продолжаем с той же позиции
            recoverJob?.cancel()
            recoverJob = viewModelScope.launch {
                _uiState.update { it.copy(isBuffering = true) }
                try {
                    val fresh = repository.getVideo(currentVideo.id)
                    val c = awaitController()
                    c.setMediaItem(buildMediaItem(fresh))
                    c.prepare()
                    c.seekTo(position)
                    c.play()
                    _uiState.update { it.copy(isBuffering = false, error = null, video = fresh) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isBuffering = false,
                            error = "Ошибка воспроизведения: ${error.errorCodeName}"
                        )
                    }
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            try {
                val token = SessionToken(
                    appContext,
                    ComponentName(appContext, PlaybackService::class.java)
                )
                val future = MediaController.Builder(appContext, token).buildAsync()
                controllerFuture = future
                val c = future.await()
                c.addListener(playerListener)
                controller = c
                controllerFuture = null
                controllerDeferred.complete(c)
                startPolling()
            } catch (e: CancellationException) {
                controllerFuture?.let { MediaController.releaseFuture(it) }
                controllerFuture = null
                throw e
            } catch (e: Exception) {
                controllerDeferred.completeExceptionally(e)
            }
        }
    }

    fun onSharedText(text: String) {
        val videoId = LinkParser.parseVideoId(text)
        if (videoId == null) {
            _uiState.update {
                it.copy(error = "В присланном тексте не найдена ссылка на видео YouTube")
            }
            return
        }
        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, video = null) }
            try {
                val info = repository.getVideo(videoId)
                _uiState.update { it.copy(isLoading = false, video = info) }
                startPlayback(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = errorMessage(e)) }
            }
        }
    }

    fun playPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seekTo(positionMs: Long) {
        controller?.let { c ->
            val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            c.seekTo(
                if (duration != null) positionMs.coerceIn(0L, duration)
                else positionMs.coerceAtLeast(0L)
            )
        }
    }

    fun skipBy(deltaMs: Long) {
        controller?.let { c ->
            val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            val target = c.currentPosition + deltaMs
            c.seekTo(
                if (duration != null) target.coerceIn(0L, duration) else target.coerceAtLeast(0L)
            )
        }
    }

    fun stop() {
        controller?.run {
            stop()
            clearMediaItems()
        }
        _uiState.update {
            PlayerUiState()
        }
    }

    private suspend fun startPlayback(info: VideoInfo) {
        val c = try {
            awaitController()
        } catch (e: Exception) {
            _uiState.update { it.copy(error = "Не удалось запустить плеер") }
            return
        }
        c.setMediaItem(buildMediaItem(info))
        c.prepare()
        c.play()
    }

    private fun buildMediaItem(info: VideoInfo): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(info.title)
            .setArtist(info.author)
            .setDurationMs(info.durationSeconds?.let { it * 1000L })
            .setArtworkUri(info.thumbnailUrl?.toUri())
            .build()
        return MediaItem.Builder()
            .setMediaId(info.id)
            .setUri(info.audioUrl)
            .setMediaMetadata(metadata)
            .build()
    }

    private suspend fun awaitController(): MediaController =
        withTimeoutOrNull(10_000) { controllerDeferred.await() }
            ?: throw IOException("Плеер не отвечает")

    private fun startPolling() = viewModelScope.launch {
        while (isActive) {
            controller?.let { c ->
                val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                _uiState.update {
                    it.copy(
                        isPlaying = c.isPlaying,
                        isBuffering = c.playbackState == Player.STATE_BUFFERING,
                        positionMs = c.currentPosition.coerceAtLeast(0L),
                        durationMs = duration
                    )
                }
            }
            delay(500)
        }
    }

    private fun errorMessage(e: Exception): String = when (e) {
        is org.schabi.newpipe.extractor.exceptions.ReCaptchaException ->
            "YouTube требует проверку. Открой видео в браузере по адресу: ${e.url}"
        is org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException ->
            "Видео с возрастным ограничением — не удаётся получить аудио"
        is org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException ->
            "Видео недоступно в твоём регионе"
        is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException ->
            "Видео недоступно (удалено или закрыто)"
        is org.schabi.newpipe.extractor.exceptions.ContentNotSupportedException ->
            "Этот тип видео не поддерживается"
        is YouTubeRepository.NoAudioStreamException -> e.message ?: "Аудиопоток не найден"
        is IOException -> "Проблема с сетью — проверь интернет"
        else -> {
            Log.w(TAG, "Failed to resolve video", e)
            "Не удалось получить аудио"
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller?.release()
        controller = null
        super.onCleared()
    }

    companion object {
        private const val TAG = "PlayerViewModel"
    }
}
