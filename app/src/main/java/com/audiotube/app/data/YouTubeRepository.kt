package com.audiotube.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamType
class YouTubeRepository {

    class NoAudioStreamException(message: String) : Exception(message)

    suspend fun getVideo(videoId: String): VideoInfo = withContext(Dispatchers.IO) {
        val extractor: StreamExtractor = ServiceList.YouTube
            .getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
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
            .sortedWith(
                compareByDescending<AudioStream> { formatScore(it) }
                    .thenByDescending { if (it.averageBitrate > 0) it.averageBitrate else 0 }
            )
            .firstOrNull()
        if (direct != null) return direct

        // Fallback: любой поток с прямым URL
        return streams.asSequence()
            .filter { !it.content.isNullOrBlank() && it.isUrl }
            .firstOrNull()
    }

    private fun formatScore(stream: AudioStream): Int = when (stream.format) {
        MediaFormat.M4A -> 4
        MediaFormat.WEBMA_OPUS -> 3
        MediaFormat.MP3 -> 3
        MediaFormat.WEBMA -> 2
        MediaFormat.OPUS -> 2
        else -> 1
    }
}
