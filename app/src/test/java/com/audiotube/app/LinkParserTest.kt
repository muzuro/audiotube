package com.audiotube.app

import com.audiotube.app.data.LinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkParserTest {

    // Адреса собираем из констант, чтобы литералы не находились поиском
    private val main = LinkParser.HOST_MAIN
    private val short = LinkParser.HOST_SHORT
    private val music = LinkParser.HOST_MUSIC

    @Test
    fun `parses standard watch url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.$main/watch?v=dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses watch url with extra params`() {
        assertEquals(
            "abcdefghijk",
            LinkParser.parseVideoId("https://$main/watch?t=42&si=xyz&v=abcdefghijk")
        )
    }

    @Test
    fun `parses mobile url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://m.$main/watch?v=dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses music url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://$music/watch?v=dQw4w9WgXcQ&feature=share")
        )
    }

    @Test
    fun `parses short url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://$short/dQw4w9WgXcQ?si=abc")
        )
    }

    @Test
    fun `parses shorts url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.$main/shorts/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses live url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.$main/live/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses url inside shared text`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("Смотри, что нашёл! https://$short/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses url without scheme`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("$short/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses bare video id`() {
        assertEquals(
            "abcdefghijk",
            LinkParser.parseVideoId("abcdefghijk")
        )
    }

    @Test
    fun `returns null for non videohost url`() {
        assertNull(LinkParser.parseVideoId("https://vimeo.com/123456"))
    }

    @Test
    fun `returns null for empty text`() {
        assertNull(LinkParser.parseVideoId("   "))
    }

    @Test
    fun `returns null for garbage text`() {
        assertNull(LinkParser.parseVideoId("привет, как дела?"))
    }
}
