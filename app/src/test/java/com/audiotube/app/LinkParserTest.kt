package com.audiotube.app

import com.audiotube.app.data.LinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkParserTest {

    @Test
    fun `parses standard watch url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses watch url with extra params`() {
        assertEquals(
            "abcdefghijk",
            LinkParser.parseVideoId("https://youtube.com/watch?t=42&si=xyz&v=abcdefghijk")
        )
    }

    @Test
    fun `parses mobile url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses music url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&feature=share")
        )
    }

    @Test
    fun `parses short url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://youtu.be/dQw4w9WgXcQ?si=abc")
        )
    }

    @Test
    fun `parses shorts url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses live url`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("https://www.youtube.com/live/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses url inside shared text`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("Смотри, что нашёл! https://youtu.be/dQw4w9WgXcQ")
        )
    }

    @Test
    fun `parses url without scheme`() {
        assertEquals(
            "dQw4w9WgXcQ",
            LinkParser.parseVideoId("youtu.be/dQw4w9WgXcQ")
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
    fun `returns null for non youtube url`() {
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
