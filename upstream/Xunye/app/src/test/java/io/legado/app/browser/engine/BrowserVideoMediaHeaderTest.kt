package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-297: WebView per-request headers must not leak into ExoPlayer.
 */
class BrowserVideoMediaHeaderTest {

    @Test
    fun dropsPerRequestHeaders() {
        val out = BrowserVideoMedia.sanitizeRequestHeaders(
            mapOf(
                "Range" to "bytes=0-1",
                "Accept-Encoding" to "gzip, deflate",
                "Host" to "cdn.example.com",
                "Connection" to "keep-alive",
                "Content-Length" to "2",
                "If-None-Match" to "\"abc\"",
                "Sec-Fetch-Mode" to "no-cors",
                "Proxy-Connection" to "keep-alive",
            ),
        )
        assertTrue(out.isEmpty())
    }

    @Test
    fun keepsSiteIdentityAndAuthHeaders() {
        val out = BrowserVideoMedia.sanitizeRequestHeaders(
            mapOf(
                "Referer" to "https://news.qq.com/a",
                "Origin" to "https://news.qq.com",
                "Cookie" to "sid=1",
                "Authorization" to "Bearer t",
                "User-Agent" to "ua",
                "X-Site-Token" to "v",
            ),
        )
        assertEquals("https://news.qq.com/a", out["Referer"])
        assertEquals("https://news.qq.com", out["Origin"])
        assertEquals("sid=1", out["Cookie"])
        assertEquals("Bearer t", out["Authorization"])
        assertEquals("ua", out["User-Agent"])
        assertEquals("v", out["X-Site-Token"])
    }

    @Test
    fun isCaseInsensitiveForDroppedHeaders() {
        val out = BrowserVideoMedia.sanitizeRequestHeaders(
            mapOf("rAnGe" to "bytes=0-", "ACCEPT-ENCODING" to "identity", "Referer" to "r"),
        )
        assertFalse(out.keys.any { it.equals("Range", true) })
        assertFalse(out.keys.any { it.equals("Accept-Encoding", true) })
        assertEquals("r", out["Referer"])
    }
}
