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
import com.audiotube.app.data.HistoryItem
import com.audiotube.app.data.LinkParser
import com.audiotube.app.data.PlaybackStore
import com.audiotube.app.data.VideoInfo
import com.audiotube.app.data.StreamRepository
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
import kotlin.math.abs

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    data class PlayerUiState(
        val isLoading: Boolean = false,
        val video: VideoInfo? = null,
        val error: String? = null,
        val isPlaying: Boolean = false,
        val isBuffering: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val playbackSpeed: Float = 1f,
        val history: List<HistoryItem> = emptyList()
    )

    private val appContext = application.applicationContext
    private val repository = StreamRepository()
    private val store = PlaybackStore(appContext)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val controllerDeferred = CompletableDeferred<MediaController>()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    private var resolveJob: Job? = null
    private var recoverJob: Job? = null

    /** Позиция восстановленного видео — на случай, если ре-ресолв ещё не завершён. */
    private var savedPositionMs: Long? = null
    private var lastSavedPositionMs = 0L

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
                    // За время ресолва пользователь мог переключить трек или нажать Стоп
                    if (_uiState.value.video?.id != currentVideo.id) return@launch
                    val c = awaitController()
                    c.setMediaItem(buildMediaItem(fresh), position.coerceAtLeast(0L))
                    c.prepare()
                    c.setPlaybackSpeed(_uiState.value.playbackSpeed)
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

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Пауза — подходящий момент сохранить позицию
            if (!isPlaying) saveProgressNow()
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
        restoreLastSession()
    }

    /** Восстановление после убийства процесса: карточка + позиция + скорость, без автозапуска. */
    private fun restoreLastSession() {
        _uiState.update { it.copy(history = store.loadHistory()) }
        val saved = store.loadCurrent() ?: return
        savedPositionMs = saved.positionMs
        _uiState.update {
            it.copy(video = saved.video, positionMs = saved.positionMs, playbackSpeed = saved.playbackSpeed)
        }
        // Ссылка на аудио могла протухнуть — переполучаем поток
        playVideo(
            saved.video.id,
            autoPlay = false,
            resumePositionMs = saved.positionMs,
            keepCard = true,
            playbackSpeed = saved.playbackSpeed
        )
    }

    fun onSharedText(text: String) {
        val videoId = LinkParser.parseVideoId(text)
        if (videoId == null) {
            _uiState.update {
                it.copy(error = "В присланном тексте не найдена ссылка на видео")
            }
            return
        }
        playVideo(videoId, autoPlay = true, resumePositionMs = null, playbackSpeed = 1f)
    }

    fun playFromHistory(item: HistoryItem) {
        playVideo(
            item.id,
            autoPlay = true,
            resumePositionMs = item.lastPositionMs.takeIf { it > 0 && (item.durationSeconds == null || it < item.durationSeconds * 1000 - 3000) },
            playbackSpeed = item.playbackSpeed
        )
    }

    private fun playVideo(
        videoId: String,
        autoPlay: Boolean,
        resumePositionMs: Long?,
        keepCard: Boolean = false,
        playbackSpeed: Float = 1f
    ) {
        resolveJob?.cancel()
        recoverJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !keepCard,
                    error = null,
                    video = if (keepCard) it.video else null,
                    playbackSpeed = playbackSpeed
                )
            }
            try {
                val info = repository.getVideo(videoId)
                _uiState.update { it.copy(isLoading = false, video = info) }
                val c = try {
                    awaitController()
                } catch (e: Exception) {
                    _uiState.update { it.copy(error = "Не удалось запустить плеер") }
                    return@launch
                }
                // Атомарная установка с позицией: пара setMediaItem+seekTo имеет окно,
                // за которое позиция 0 успевает сохраниться и затереть восстановленную.
                // Верхняя граница: позиция у конца трека оставит плеер в STATE_ENDED (Play — no-op)
                val maxResumeMs = (info.durationSeconds?.times(1000L) ?: Long.MAX_VALUE) - 3_000
                val startPositionMs = resumePositionMs
                    ?.takeIf { it > 0 && !info.isLive && it < maxResumeMs }
                if (startPositionMs != null) {
                    c.setMediaItem(buildMediaItem(info), startPositionMs)
                    _uiState.update { it.copy(positionMs = startPositionMs) }
                    Log.d(TAG, "restore setMediaItem startPos=$startPositionMs")
                } else {
                    c.setMediaItem(buildMediaItem(info))
                }
                c.prepare()
                // Скорость берём из состояния на момент готовности: если пользователь
                // переключил чип во время ресолва — уважаем его выбор
                val speed = _uiState.value.playbackSpeed
                c.setPlaybackSpeed(speed)
                if (autoPlay) c.play()
                savedPositionMs = null
                lastSavedPositionMs = resumePositionMs ?: 0L
                addToHistory(info, resumePositionMs ?: 0L, speed)
                store.saveCurrent(info, resumePositionMs ?: 0L, speed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Удалённое видео не должно воскресать на каждом холодном старте
                if (keepCard && e is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException) {
                    store.clearCurrent()
                    _uiState.update { it.copy(video = null) }
                }
                _uiState.update { it.copy(isLoading = false, error = errorMessage(e)) }
            }
        }
    }

    fun playPause() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            // Восстановленное видео ещё не готово (например, не было сети) — пробуем снова
            val video = _uiState.value.video
            if (video != null) {
                playVideo(
                    video.id,
                    autoPlay = true,
                    resumePositionMs = savedPositionMs,
                    keepCard = true,
                    playbackSpeed = _uiState.value.playbackSpeed
                )
            }
            return
        }
        if (c.isPlaying) c.pause() else c.play()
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

    fun setPlaybackSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
        // Скорость привязана к видео: сохраняем в текущую запись и в историю
        val video = _uiState.value.video ?: return
        updateHistorySpeed(video.id, speed)
        // Позицию в «current» пишем только когда плеер реально держит это видео:
        // иначе (тап по чипу во время ре-ресолва после холодного старта) затрём
        // сохранённую позицию нулём
        val c = controller
        if (!video.isLive && c != null && c.currentMediaItem?.mediaId == video.id) {
            store.saveCurrent(video, c.currentPosition.coerceAtLeast(0L), speed)
        }
    }

    fun stop() {
        resolveJob?.cancel()
        recoverJob?.cancel()
        saveProgressNow()
        controller?.run {
            stop()
            clearMediaItems()
        }
        store.clearCurrent()
        savedPositionMs = null
        lastSavedPositionMs = 0L
        _uiState.update {
            it.copy(
                isLoading = false,
                video = null,
                error = null,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                playbackSpeed = 1f
            )
        }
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
                val position = c.currentPosition.coerceAtLeast(0L)
                _uiState.update {
                    it.copy(
                        isPlaying = c.isPlaying,
                        isBuffering = c.playbackState == Player.STATE_BUFFERING,
                        positionMs = position,
                        durationMs = duration
                    )
                }
                // Периодическое сохранение прогресса — не чаще раза в 5 секунд хода;
                // тяжёлую историю на диск пишем только на паузе/стопе
                if (c.mediaItemCount > 0 && abs(position - lastSavedPositionMs) >= 5_000) {
                    saveProgressNow(writeHistory = false)
                }
            }
            delay(500)
        }
    }

    /** Записать прогресс. [writeHistory] — писать ли позицию и в историю (на паузе/стопе, не каждый тик). */
    private fun saveProgressNow(writeHistory: Boolean = true) {
        val video = _uiState.value.video ?: return
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        if (c.currentMediaItem?.mediaId != video.id) return
        val position = c.currentPosition.coerceAtLeast(0L)
        if (video.isLive) return
        lastSavedPositionMs = position
        store.saveCurrent(video, position, _uiState.value.playbackSpeed)
        if (writeHistory) updateHistoryPosition(video.id, position)
    }

    private fun addToHistory(info: VideoInfo, positionMs: Long, playbackSpeed: Float) {
        val item = HistoryItem(
            id = info.id,
            title = info.title,
            author = info.author,
            thumbnailUrl = info.thumbnailUrl,
            durationSeconds = info.durationSeconds,
            lastPositionMs = positionMs,
            playbackSpeed = playbackSpeed
        )
        val updated = (listOf(item) + _uiState.value.history.filter { it.id != info.id }).take(10)
        _uiState.update { it.copy(history = updated) }
        store.saveHistory(updated)
    }

    private fun updateHistoryPosition(videoId: String, positionMs: Long) {
        val history = _uiState.value.history
        val index = history.indexOfFirst { it.id == videoId }
        if (index < 0) return
        val updated = history.toMutableList()
        updated[index] = updated[index].copy(lastPositionMs = positionMs)
        _uiState.update { it.copy(history = updated) }
        store.saveHistory(updated)
    }

    private fun updateHistorySpeed(videoId: String, speed: Float) {
        val history = _uiState.value.history
        val index = history.indexOfFirst { it.id == videoId }
        if (index < 0) return
        val updated = history.toMutableList()
        updated[index] = updated[index].copy(playbackSpeed = speed)
        _uiState.update { it.copy(history = updated) }
        store.saveHistory(updated)
    }

    private fun errorMessage(e: Exception): String = when (e) {
        is org.schabi.newpipe.extractor.exceptions.ReCaptchaException ->
            "Сервис требует проверку. Открой видео в браузере по адресу: ${e.url}"
        is org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException ->
            "Видео с возрастным ограничением — не удаётся получить аудио"
        is org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException ->
            "Видео недоступно в твоём регионе"
        is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException ->
            "Видео недоступно (удалено или закрыто)"
        is org.schabi.newpipe.extractor.exceptions.ContentNotSupportedException ->
            "Этот тип видео не поддерживается"
        is StreamRepository.NoAudioStreamException -> e.message ?: "Аудиопоток не найден"
        is IOException -> "Проблема с сетью — проверь интернет"
        else -> {
            Log.w(TAG, "Failed to resolve video", e)
            "Не удалось получить аудио"
        }
    }

    override fun onCleared() {
        saveProgressNow()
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
