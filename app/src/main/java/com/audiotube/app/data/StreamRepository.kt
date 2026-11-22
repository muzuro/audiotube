package com.audiotube.app.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamType

class StreamRepository {

    class NoAudioStreamException(message: String) : Exception(message)

    suspend fun getVideo(videoId: String): VideoInfo = withContext(Dispatchers.IO) {
        val pageUrl = "https://www." + LinkParser.HOST_MAIN + "/watch?v=$videoId"
        // первый сервис в списке — основной видеохостинг (порядок в библиотеке стабилен)
        val service = ServiceList.all().first()
        val extractor: StreamExtractor = service.getStreamExtractor(pageUrl)
        extractor.fetchPage()

        val audio = selectAudioStream(extractor.audioStreams)
            ?: throw NoAudioStreamException(
                "Видео не отдаёт аудиопоток (возможно, оно защищено или ещё не обработано)"
            )

        val streamType = extractor.streamType
        val isLive = streamType == StreamType.LIVE_STREAM ||
            streamType == StreamType.AUDIO_LIVE_STREAM
        val lengthSeconds = extractor.length

        VideoInfo(
            id = videoId,
            title = extractor.name ?: videoId,
            author = extractor.uploaderName ?: "",
            durationSeconds = if (isLive || lengthSeconds <= 0) null else lengthSeconds,
            isLive = isLive,
            thumbnailUrl = selectThumbnail(extractor),
            audioUrl = audio.content
        )
    }

    private fun selectThumbnail(extractor: StreamExtractor): String? =
        runCatching { extractor.thumbnails }
            .getOrNull()
            ?.maxByOrNull { it.width * it.height }
            ?.url

    private fun selectAudioStream(streams: List<AudioStream>): AudioStream? {
        val direct = streams.asSequence()
            .filter { !it.content.isNullOrBlank() && it.isUrl }
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.deliveryMethod == DeliveryMethod.HLS }
            .toList()

        // Fallback: любой поток с прямым URL
        val candidates = direct.ifEmpty {
            streams.filter { !it.content.isNullOrBlank() && it.isUrl }
        }
        if (candidates.isEmpty()) return null

        // У видео бывает несколько дорожек (автодубляж, тифлокомментарий).
        // Берём оригинальную; без явного типа — что есть.
        val withoutDescriptive = candidates
            .filter { it.audioTrackType != AudioTrackType.DESCRIPTIVE }
            .ifEmpty { candidates }
        val preferred = withoutDescriptive
            .filter { it.audioTrackType == AudioTrackType.ORIGINAL }
            .ifEmpty { withoutDescriptive }

        val selected = preferred.sortedWith(
            compareByDescending<AudioStream> { formatScore(it) }
                .thenByDescending { if (it.averageBitrate > 0) it.averageBitrate else 0 }
        ).firstOrNull()
        Log.d(
            TAG,
            "Audio stream: type=${selected?.audioTrackType} locale=${selected?.audioLocale} " +
                "bitrate=${selected?.averageBitrate} of ${streams.size} streams " +
                "(tracks: ${streams.mapNotNull { it.audioTrackType }.distinct()})"
        )
        return selected
    }

    private fun formatScore(stream: AudioStream): Int = when (stream.format) {
        MediaFormat.M4A -> 4
        MediaFormat.WEBMA_OPUS -> 3
        MediaFormat.MP3 -> 3
        MediaFormat.WEBMA -> 2
        MediaFormat.OPUS -> 2
        else -> 1
    }

    companion object {
        private const val TAG = "StreamRepository"
    }
}
