package com.kingdom.browser.downloads

import org.json.JSONArray
import org.json.JSONTokener
import java.net.URI
import java.util.Locale

data class DetectedPageMedia(
    val url: String,
    val mimeType: String?,
    val title: String,
    val kind: String
) {
    val isDirectDownload: Boolean
        get() {
            val path = runCatching { URI(url).path.orEmpty().lowercase(Locale.ROOT) }
                .getOrDefault("")
            if (PageMediaDetector.MANIFEST_EXTENSIONS.any { path.endsWith(it) }) return false
            val hasMediaMime = mimeType?.lowercase(Locale.ROOT)?.let {
                it.startsWith("video/") || it.startsWith("audio/")
            } == true
            return hasMediaMime || PageMediaDetector.DIRECT_EXTENSIONS.any { path.endsWith(it) }
        }
}

object PageMediaDetector {
    /**
     * Reads only media URLs already exposed by the page's DOM.
     * It does not inspect protected network traffic, execute page-provided code,
     * bypass DRM, or attempt to turn blob/HLS/DASH streams into files.
     */
    const val SCRIPT = """(function(){
      try {
        const found = new Map();
        const add = (raw, type, label) => {
          if (!raw || typeof raw !== 'string') return;
          let url;
          try { url = new URL(raw, document.baseURI); } catch (_) { return; }
          if (url.protocol !== 'https:' && url.protocol !== 'http:') return;
          if (url.href.length > 4096) return;
          const key = url.href;
          if (!found.has(key)) found.set(key, {
            url:key,
            mimeType:(type || '').slice(0,120),
            title:(label || document.title || 'Media').toString().slice(0,160)
          });
        };
        document.querySelectorAll('video, audio').forEach((node) => {
          const label = node.getAttribute('aria-label') || node.getAttribute('title') || document.title;
          add(node.currentSrc || node.src, node.getAttribute('type'), label);
          node.querySelectorAll('source').forEach((source) => add(source.src, source.type, label));
        });
        document.querySelectorAll('[data-video-url], [data-audio-url], [data-stream-url]').forEach((node) => {
          const label = node.getAttribute('aria-label') || node.getAttribute('title') || document.title;
          add(node.getAttribute('data-video-url') || node.getAttribute('data-audio-url') || node.getAttribute('data-stream-url'),
              node.getAttribute('data-mime-type') || node.getAttribute('type'), label);
        });
        document.querySelectorAll('meta[property^="og:video"], meta[property^="og:audio"], meta[name="twitter:player:stream"]').forEach((meta) => {
          add(meta.content, meta.getAttribute('type'), document.title);
        });
        document.querySelectorAll('link[rel="video_src"]').forEach((link) => {
          add(link.href, link.getAttribute('type'), document.title);
        });
        return JSON.stringify(Array.from(found.values()).slice(0,40));
      } catch (_) { return '[]'; }
    })()"""

    fun parseJavascriptResult(raw: String?): List<DetectedPageMedia> {
        if (raw.isNullOrBlank() || raw == "null") return emptyList()
        return runCatching {
            val decoded = JSONTokener(raw).nextValue() as? String ?: return emptyList()
            val array = JSONArray(decoded)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").trim()
                    if (!isSafeHttpUrl(url)) continue
                    val mime = item.optString("mimeType").trim().takeIf { it.isNotBlank() && it != "null" }
                    val title = item.optString("title").trim().take(160).ifBlank { "Media" }
                    val kind = when {
                        mime?.startsWith("audio/", true) == true -> "Audio"
                        mime?.startsWith("video/", true) == true -> "Video"
                        else -> "Media"
                    }
                    val media = DetectedPageMedia(url, mime, title, kind)
                    if (media.isDirectDownload) add(media)
                }
            }.distinctBy { it.url }.take(40)
        }.getOrDefault(emptyList())
    }

    private fun isSafeHttpUrl(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            !uri.host.isNullOrBlank() && uri.rawUserInfo == null && raw.length <= 4096
    }.getOrDefault(false)

    internal val MANIFEST_EXTENSIONS = listOf(".m3u8", ".m3u", ".mpd", ".ism/manifest")
    internal val DIRECT_EXTENSIONS = listOf(
        ".mp4", ".webm", ".m4v", ".mov", ".mkv", ".mp3", ".m4a",
        ".aac", ".ogg", ".opus", ".wav", ".flac", ".3gp"
    )
}
