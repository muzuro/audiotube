package com.audiotube.app.data

object LinkParser {

    private const val VIDEO_ID = "[A-Za-z0-9_-]{11}"

    private val PATTERNS = listOf(
        // https://www.youtube.com/watch?v=ID (v= может идти после других параметров)
        Regex("""(?:https?://)?(?:www\.|m\.)?youtube\.com/watch\?(?:[^\s#]*&)?v=($VIDEO_ID)"""),
        // https://music.youtube.com/watch?v=ID
        Regex("""(?:https?://)?music\.youtube\.com/watch\?(?:[^\s#]*&)?v=($VIDEO_ID)"""),
        // https://youtu.be/ID
        Regex("""(?:https?://)?(?:www\.)?youtu\.be/($VIDEO_ID)"""),
        // https://www.youtube.com/shorts/ID, /live/ID, /embed/ID, /v/ID
        Regex("""(?:https?://)?(?:www\.|m\.)?youtube\.com/(?:shorts|live|embed|v)/($VIDEO_ID)""")
    )

    private val BARE_ID = Regex("^$VIDEO_ID$")

    /**
     * Извлекает ID видео из произвольного текста (ссылка, текст «поделиться»
     * с пояснением, голый ID). Возвращает null, если видео YouTube не найдено.
     */
    fun parseVideoId(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        BARE_ID.matchEntire(trimmed)?.let { return trimmed }
        for (pattern in PATTERNS) {
            pattern.find(trimmed)?.let { return it.groupValues[1] }
        }
        return null
    }
}
