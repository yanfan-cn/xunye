package io.legado.app.browser.engine

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * SPEC-225: logcat-only diagnostics for 净视 start / HLS parse failures.
 */
object BrowserVideoPlayDiag {
    private const val TAG = "Diag225"
    private const val PEEK_BYTES = 1024
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 8_000

    private val peekExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "BrowserVideoPlayDiag").apply { isDaemon = true }
    }

    fun logBuild(
        offer: BrowserVideoOffer,
        playUa: String,
        headers: Map<String, String>,
        forceUserAgent: String?,
        droppedHeaders: Set<String> = emptySet(),
    ) {
        val uaTag = when {
            !forceUserAgent.isNullOrBlank() -> "forced-desktop"
            playUa.contains("Mobile", ignoreCase = true) -> "mobile"
            playUa.contains("Windows", ignoreCase = true) -> "desktop"
            else -> "other"
        }
        val cookie = headerIgnoreCase(headers, "Cookie")
        val referer = headerIgnoreCase(headers, "Referer")
        val origin = headerIgnoreCase(headers, "Origin")
        Log.i(
            TAG,
            "build isHls=${offer.isHls || offer.url.contains(".m3u8", true)} " +
                "ua=$uaTag cookie=${cookie != null} referer=${referer != null} " +
                "origin=${origin != null} page=${clip(offer.pageUrl, 96)} " +
                "url=${clip(offer.url, 220)} " +
                "hdr=${clip(headers.keys.joinToString(","), 120)} " +
                "dropped=${clip(droppedHeaders.joinToString(","), 120)}",
        )
    }

    /** Fire-and-forget HTTP peek with the same UA/headers used for playback. */
    fun peekOnFailure(
        offer: BrowserVideoOffer,
        playUa: String,
        headers: Map<String, String>,
        reason: String?,
    ) {
        peekExecutor.execute {
            runCatching {
                val conn = (URL(offer.url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = CONNECT_MS
                    readTimeout = READ_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", playUa)
                    headers.forEach { (k, v) ->
                        if (!k.equals("User-Agent", true) && v.isNotBlank()) {
                            setRequestProperty(k, v)
                        }
                    }
                }
                val code = conn.responseCode
                val type = conn.contentType.orEmpty()
                val length = conn.contentLengthLong
                val stream = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?: run {
                        Log.w(TAG, "peek fail reason=${reason ?: "?"} code=$code type=$type body=<none>")
                        conn.disconnect()
                        return@execute
                    }
                val prefix = readPrefix(stream, PEEK_BYTES)
                stream.close()
                conn.disconnect()
                Log.w(
                    TAG,
                    "peek fail reason=${reason ?: "?"} code=$code type=$type " +
                        "contentLength=$length read=${prefix.size} head=${hexHead(prefix)}",
                )
            }.onFailure {
                Log.w(TAG, "peek error reason=${reason ?: "?"} ${it.javaClass.simpleName}: ${it.message}")
            }
        }
    }

    /** SPEC-297: read a small header-ish prefix, never the whole video. */
    private fun readPrefix(stream: java.io.InputStream, max: Int): ByteArray {
        val out = ByteArray(max)
        var read = 0
        while (read < max) {
            val n = stream.read(out, read, max - read)
            if (n <= 0) break
            read += n
        }
        return if (read == max) out else out.copyOf(read)
    }

    private fun hexHead(bytes: ByteArray, max: Int = 16): String =
        bytes.take(max).joinToString(" ") { "%02x".format(it) }

    private fun headerIgnoreCase(headers: Map<String, String>, name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, true) }?.value?.takeIf { it.isNotBlank() }

    private fun clip(s: String, max: Int): String {
        val t = s.trim()
        return if (t.length <= max) t else t.take(max) + "…"
    }
}
