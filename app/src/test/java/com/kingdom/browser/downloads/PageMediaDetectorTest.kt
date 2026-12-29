package com.kingdom.browser.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMediaDetectorTest {
    @Test fun parsesDirectVideoAndAudioUrls() {
        val raw = "\"" + """[{"url":"https://cdn.example/video.mp4","mimeType":"video/mp4","title":"Episode"},{"url":"https://cdn.example/audio","mimeType":"audio/mpeg","title":"Track"}]""" + "\""
        val found = PageMediaDetector.parseJavascriptResult(raw)
        assertEquals(2, found.size)
        assertEquals("Video", found[0].kind)
        assertEquals("Audio", found[1].kind)
    }

    @Test fun rejectsBlobAndNonWebUrls() {
        val raw = "\"" + """[{"url":"blob:https://example.com/123","mimeType":"video/mp4"},{"url":"file:///sdcard/movie.mp4","mimeType":"video/mp4"},{"url":"javascript:alert(1)","mimeType":"video/mp4"}]""" + "\""
        assertTrue(PageMediaDetector.parseJavascriptResult(raw).isEmpty())
    }

    @Test fun rejectsPlaylistFormatsThatAndroidDownloadManagerCannotSaveAsFiles() {
        val raw = "\"" + """[{"url":"https://cdn.example/master.m3u8","mimeType":"application/vnd.apple.mpegurl"},{"url":"https://cdn.example/manifest.mpd","mimeType":"application/dash+xml"}]""" + "\""
        assertTrue(PageMediaDetector.parseJavascriptResult(raw).isEmpty())
    }

    @Test fun deduplicatesSameMediaUrl() {
        val raw = "\"" + """[{"url":"https://cdn.example/movie.mp4","mimeType":"","title":"One"},{"url":"https://cdn.example/movie.mp4","mimeType":"","title":"Two"}]""" + "\""
        assertEquals(1, PageMediaDetector.parseJavascriptResult(raw).size)
    }
}
