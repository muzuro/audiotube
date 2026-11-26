package com.audiotube.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val id: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    /** Где остановился пользователь, мс. */
    val lastPositionMs: Long,
    /** Скорость воспроизведения, выбранная для этого видео. */
    val playbackSpeed: Float = 1f
)

/** Восстановленное «текущее» видео. */
data class SavedCurrent(
    val video: VideoInfo,
    val positionMs: Long,
    val playbackSpeed: Float
)

/**
 * Хранение текущего воспроизведения и истории в SharedPreferences.
 * Прямой URL аудио не сохраняется: он живёт ~6 часов, при восстановлении
 * поток переполучается через экстрактор.
 */
class PlaybackStore(context: Context) {

    private val prefs = context.getSharedPreferences("playback", Context.MODE_PRIVATE)

    /** Сохранить текущее видео с позицией и скоростью. */
    fun saveCurrent(video: VideoInfo, positionMs: Long, playbackSpeed: Float) {
        val obj = JSONObject()
            .put(KEY_ID, video.id)
            .put(KEY_TITLE, video.title)
            .put(KEY_AUTHOR, video.author)
            .put(KEY_DURATION, video.durationSeconds ?: -1L)
            .put(KEY_LIVE, video.isLive)
            .put(KEY_THUMB, video.thumbnailUrl ?: "")
            .put(KEY_POSITION, positionMs)
            .put(KEY_SPEED, playbackSpeed.toDouble())
        prefs.edit().putString(KEY_CURRENT, obj.toString()).apply()
    }

    /** Восстановить текущее видео: метаданные + позиция + скорость (audioUrl пустой — нужен ре-ресолв). */
    fun loadCurrent(): SavedCurrent? {
        val raw = prefs.getString(KEY_CURRENT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val duration = obj.optLong(KEY_DURATION, -1L)
            SavedCurrent(
                video = VideoInfo(
                    id = obj.getString(KEY_ID),
                    title = obj.getString(KEY_TITLE),
                    author = obj.optString(KEY_AUTHOR),
                    durationSeconds = if (duration <= 0) null else duration,
                    isLive = obj.optBoolean(KEY_LIVE, false),
                    thumbnailUrl = obj.optString(KEY_THUMB).ifEmpty { null },
                    audioUrl = ""
                ),
                positionMs = obj.optLong(KEY_POSITION, 0L),
                playbackSpeed = obj.optDouble(KEY_SPEED, 1.0).toFloat()
            )
        }.getOrNull()
    }

    fun clearCurrent() {
        prefs.edit().remove(KEY_CURRENT).apply()
    }

    fun saveHistory(items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put(KEY_ID, item.id)
                    .put(KEY_TITLE, item.title)
                    .put(KEY_AUTHOR, item.author)
                    .put(KEY_THUMB, item.thumbnailUrl ?: "")
                    .put(KEY_DURATION, item.durationSeconds ?: -1L)
                    .put(KEY_POSITION, item.lastPositionMs)
                    .put(KEY_SPEED, item.playbackSpeed.toDouble())
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { JSONArray(raw) }
            .getOrNull()
            ?.let { arr ->
                // Один битый элемент не должен обнулять всю историю
                (0 until arr.length()).mapNotNull { i ->
                    runCatching {
                        val obj = arr.getJSONObject(i)
                        val duration = obj.optLong(KEY_DURATION, -1L)
                        HistoryItem(
                            id = obj.getString(KEY_ID),
                            title = obj.getString(KEY_TITLE),
                            author = obj.optString(KEY_AUTHOR),
                            thumbnailUrl = obj.optString(KEY_THUMB).ifEmpty { null },
                            durationSeconds = if (duration <= 0) null else duration,
                            lastPositionMs = obj.optLong(KEY_POSITION, 0L),
                            playbackSpeed = obj.optDouble(KEY_SPEED, 1.0).toFloat()
                        )
                    }.getOrNull()
                }
            }
            ?: emptyList()
    }

    private companion object {
        const val KEY_CURRENT = "current"
        const val KEY_HISTORY = "history"
        const val KEY_ID = "id"
        const val KEY_TITLE = "title"
        const val KEY_AUTHOR = "author"
        const val KEY_DURATION = "duration"
        const val KEY_LIVE = "live"
        const val KEY_THUMB = "thumb"
        const val KEY_POSITION = "position"
        const val KEY_SPEED = "speed"
    }
}
