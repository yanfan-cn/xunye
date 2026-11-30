package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-278: the address/NTP resolver is the single funnel for typed, pasted and
 * intent-supplied text, so the length guard has to hold here as well.
 */
class BrowserNavigationInputLimitTest {

    @Test
    fun overlongInputNeverResolvesToAUrl() {
        val huge = "a".repeat(BrowserInputLimits.MAX_SUBMIT_CHARS + 1)
        assertEquals("", resolveBrowserNavigationInput(huge, BrowserSearchEngine.Baidu))
    }

    @Test
    fun overlongPastedUrlIsRejectedToo() {
        val hugeUrl = "https://example.com/?q=" + "b".repeat(BrowserInputLimits.MAX_SUBMIT_CHARS)
        assertEquals("", resolveBrowserNavigationInput(hugeUrl, BrowserSearchEngine.Baidu))
    }

    @Test
    fun normalInputStillResolves() {
        assertTrue(
            resolveBrowserNavigationInput("example.com", BrowserSearchEngine.Baidu)
                .startsWith("https://example.com"),
        )
        assertTrue(
            resolveBrowserNavigationInput("苹果", BrowserSearchEngine.Baidu).contains("wd="),
        )
    }

    @Test
    fun inputAtTheLimitStillResolves() {
        val atLimit = "a".repeat(BrowserInputLimits.MAX_SUBMIT_CHARS)
        assertTrue(resolveBrowserNavigationInput(atLimit, BrowserSearchEngine.Baidu).isNotEmpty())
    }
}
