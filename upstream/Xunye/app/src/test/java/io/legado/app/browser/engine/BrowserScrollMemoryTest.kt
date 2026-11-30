package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC-279: per-URL memory used by history restore. */
class BrowserScrollMemoryTest {

    @Test
    fun exactUrlWins() {
        val url = "https://scroll-test.example/a#one"
        BrowserScrollMemory.remember(url, 420)
        assertEquals(420, BrowserScrollMemory.recall(url))
    }

    @Test
    fun fragmentFallbackFindsTheSameDocument() {
        val url = "https://scroll-test.example/b#one"
        BrowserScrollMemory.remember(url, 333)
        assertEquals(333, BrowserScrollMemory.recall("https://scroll-test.example/b#two"))
    }

    @Test
    fun zeroAndMissingValuesAreSafe() {
        BrowserScrollMemory.markRestored()
        BrowserScrollMemory.remember("https://scroll-test.example/c", 0)
        assertEquals(0, BrowserScrollMemory.recall("https://scroll-test.example/c"))
        assertNull(BrowserScrollMemory.recall("https://scroll-test.example/missing"))
        assertNull(BrowserScrollMemory.recall(""))
    }

    @Test
    fun restoreGuardIgnoresZeroButAllowsLaterZero() {
        val url = "https://scroll-test.example/guard"
        BrowserScrollMemory.remember(url, 512)
        BrowserScrollMemory.armRestore(url)
        BrowserScrollMemory.remember(url, 0)
        assertEquals(512, BrowserScrollMemory.recall(url))
        BrowserScrollMemory.markRestored()
        BrowserScrollMemory.remember(url, 0)
        assertEquals(0, BrowserScrollMemory.recall(url))
    }
}
