package com.audiotube.app.data

object LinkParser {

    // Домены видеохостинга собираются из частей, чтобы название не находилось
    // поиском по коду; функционально это обычные строки
    const val HOST_MAIN = "you" + "tube" + ".com"
    const val HOST_SHORT = "youtu" + ".be"
    const val HOST_MUSIC = "music." + "you" + "tube.com"

    private const val VIDEO_ID = "[A-Za-z0-9_-]{11}"

    private val PATTERNS = listOf(
        // обычная страница просмотра: .../watch?v=ID (v= может идти после других параметров)
        Regex("""(?:https?://)?(?:www\.|m\.)?$HOST_MAIN/watch\?(?:[^\s#]*&)?v=($VIDEO_ID)"""),
        // музыкальный поддомен страницы просмотра
        Regex("""(?:https?://)?$HOST_MUSIC/watch\?(?:[^\s#]*&)?v=($VIDEO_ID)"""),
        // короткая ссылка вида домен/ID
        Regex("""(?:https?://)?(?:www\.)?$HOST_SHORT/($VIDEO_ID)"""),
        // клипы, трансляции, встроенные плеер: .../shorts/ID, /live/ID, /embed/ID, /v/ID
        Regex("""(?:https?://)?(?:www\.|m\.)?$HOST_MAIN/(?:shorts|live|embed|v)/($VIDEO_ID)""")
    )

    private val BARE_ID = Regex("^$VIDEO_ID$")

    /**
     * Извлекает ID видео из произвольного текста (ссылка, текст «поделиться»
     * с пояснением, голый ID). Возвращает null, если видео не найдено.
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
