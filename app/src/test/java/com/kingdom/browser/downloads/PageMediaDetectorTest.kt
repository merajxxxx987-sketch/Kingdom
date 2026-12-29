package com.kingdom.browser.downloads

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMediaDetectorTest {
    private fun result(json: String) = PageMediaDetector.parseJavascriptResult(JSONObject.quote(json))

    @Test fun parsesDirectVideoAndAudioUrls() {
        val found = result("""[{"url":"https://cdn.example/video.mp4","mimeType":"video/mp4","title":"Episode"},{"url":"https://cdn.example/audio","mimeType":"audio/mpeg","title":"Track"}]""")
        assertEquals(2, found.size)
        assertEquals("Video", found[0].kind)
        assertEquals("Audio", found[1].kind)
    }

    @Test fun rejectsBlobAndNonWebUrls() {
        val found = result("""[{"url":"blob:https://example.com/123","mimeType":"video/mp4"},{"url":"file:///sdcard/movie.mp4","mimeType":"video/mp4"},{"url":"javascript:alert(1)","mimeType":"video/mp4"}]""")
        assertTrue(found.isEmpty())
    }

    @Test fun rejectsPlaylistFormatsThatAndroidDownloadManagerCannotSaveAsFiles() {
        val found = result("""[{"url":"https://cdn.example/master.m3u8","mimeType":"application/vnd.apple.mpegurl"},{"url":"https://cdn.example/manifest.mpd","mimeType":"application/dash+xml"}]""")
        assertTrue(found.isEmpty())
    }

    @Test fun rejectsManifestUrlsEvenWhenServerLabelsThemAsVideo() {
        val found = result("""[{"url":"https://cdn.example/master.m3u8?token=abc","mimeType":"video/mp4"},{"url":"https://cdn.example/stream.mpd","mimeType":"video/webm"},{"url":"https://cdn.example/live.ism/manifest","mimeType":"video/mp4"}]""")
        assertTrue(found.isEmpty())
    }

    @Test fun deduplicatesSameMediaUrl() {
        val found = result("""[{"url":"https://cdn.example/movie.mp4","mimeType":"","title":"One"},{"url":"https://cdn.example/movie.mp4","mimeType":"","title":"Two"}]""")
        assertEquals(1, found.size)
    }
}
