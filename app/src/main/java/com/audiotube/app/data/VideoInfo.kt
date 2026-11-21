package com.audiotube.app.data

data class VideoInfo(
    val id: String,
    val title: String,
    val author: String,
    /** Длительность в секундах; null для live-трансляций. */
    val durationSeconds: Long?,
    val isLive: Boolean,
    val thumbnailUrl: String?,
    val audioUrl: String
)
