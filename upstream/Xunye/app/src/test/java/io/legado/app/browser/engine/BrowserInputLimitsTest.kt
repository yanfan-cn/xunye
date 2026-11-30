package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-278: the omnibox / persisted-text limits that stop a long paste from reaching
 * `loadUrl` or SharedPreferences.
 */
class BrowserInputLimitsTest {

    private val limit = BrowserInputLimits.MAX_SUBMIT_CHARS

    @Test
    fun shortTextIsUntouched() {
        val result = BrowserInputLimits.clampSubmit("https://www.bilibili.com/video/BV1xx")
        assertEquals("https://www.bilibili.com/video/BV1xx", result.text)
        assertFalse(result.clamped)
    }

    @Test
    fun textAtTheLimitIsNotClamped() {
        val exact = "a".repeat(limit)
        val result = BrowserInputLimits.clampSubmit(exact)
        assertEquals(limit, result.text.length)
        assertFalse(result.clamped)
        assertFalse(BrowserInputLimits.exceedsSubmitLimit(exact))
    }

    /** The reported crash: paste a whole document into the address bar. */
    @Test
    fun oversizedPasteIsClampedAndReported() {
        val huge = "x".repeat(limit * 4)
        val result = BrowserInputLimits.clampSubmit(huge)
        assertEquals(limit, result.text.length)
        assertTrue(result.clamped)
        assertTrue(result.text.all { it == 'x' })
        assertTrue(BrowserInputLimits.exceedsSubmitLimit(huge))
    }

    @Test
    fun nullAndEmptyAreSafe() {
        assertEquals("", BrowserInputLimits.clampSubmit(null).text)
        assertFalse(BrowserInputLimits.clampSubmit(null).clamped)
        assertEquals("", BrowserInputLimits.clampSubmit("").text)
        assertFalse(BrowserInputLimits.exceedsSubmitLimit(null))
    }

    @Test
    fun persistedLabelIsTrimmedAndBounded() {
        assertNull(BrowserInputLimits.clampPersistedLabel(null))
        assertNull(BrowserInputLimits.clampPersistedLabel("   "))
        assertEquals("标题", BrowserInputLimits.clampPersistedLabel("  标题 "))
        val long = "标".repeat(BrowserInputLimits.MAX_PERSISTED_LABEL_CHARS + 50)
        assertEquals(
            BrowserInputLimits.MAX_PERSISTED_LABEL_CHARS,
            BrowserInputLimits.clampPersistedLabel(long)!!.length,
        )
    }

    @Test
    fun unusablePersistedUrlsAreDropped() {
        assertNull(BrowserInputLimits.usablePersistedUrl(null))
        assertNull(BrowserInputLimits.usablePersistedUrl("  "))
        assertNull(BrowserInputLimits.usablePersistedUrl("https://a.test/\nhttps://b.test/"))
        assertNull(BrowserInputLimits.usablePersistedUrl("https://a.test/" + "p".repeat(limit)))
        assertEquals(
            "https://www.bilibili.com/",
            BrowserInputLimits.usablePersistedUrl("  https://www.bilibili.com/ "),
        )
    }
}
