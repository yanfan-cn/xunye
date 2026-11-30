package io.legado.app.browser.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPageHealthTest {
    @Test
    fun onlyHttpPagesAreEligible() {
        assertTrue(BrowserPageHealth.isEligibleUrl("https://example.com/a"))
        assertTrue(BrowserPageHealth.isEligibleUrl("http://example.com/a"))
        assertFalse(BrowserPageHealth.isEligibleUrl("about:blank"))
        assertFalse(BrowserPageHealth.isEligibleUrl("file:///tmp/a.html"))
        assertFalse(BrowserPageHealth.isEligibleUrl(null))
    }

    @Test
    fun autoReloadHappensOncePerUrl() {
        val url = "https://example.com/blank"
        assertTrue(BrowserPageHealth.shouldAutoReload(url, null))
        assertFalse(BrowserPageHealth.shouldAutoReload(url, url))
        assertTrue(BrowserPageHealth.shouldAutoReload("$url?next=1", url))
    }
}
