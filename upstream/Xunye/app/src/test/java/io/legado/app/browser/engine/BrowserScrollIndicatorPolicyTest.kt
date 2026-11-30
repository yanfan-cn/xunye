package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-280: fast-scroll handle decisions. */
class BrowserScrollIndicatorPolicyTest {

    @Test
    fun fractionIsClampedAndSafeForShortPages() {
        assertEquals(0f, BrowserScrollIndicatorPolicy.fraction(10, 0), 0.0001f)
        assertEquals(0.25f, BrowserScrollIndicatorPolicy.fraction(25, 100), 0.0001f)
        assertEquals(1f, BrowserScrollIndicatorPolicy.fraction(200, 100), 0.0001f)
    }

    @Test
    fun thresholdIsInclusive() {
        assertFalse(BrowserScrollIndicatorPolicy.isFast(1199))
        assertTrue(BrowserScrollIndicatorPolicy.isFast(1200))
        assertTrue(BrowserScrollIndicatorPolicy.isFast(-1200))
    }

    @Test
    fun shortPagesNeverShowTheHandle() {
        assertFalse(BrowserScrollIndicatorPolicy.shouldShow(5000, 0))
        assertTrue(BrowserScrollIndicatorPolicy.shouldShow(-2400, 100))
    }

    @Test
    fun dragMovesByDistanceOverDraggableTrack() {
        assertEquals(
            0.45f,
            BrowserScrollIndicatorPolicy.dragFraction(0.2f, 100f, 400f),
            0.0001f,
        )
        assertEquals(
            1f,
            BrowserScrollIndicatorPolicy.dragFraction(0.9f, 400f, 400f),
            0.0001f,
        )
        assertEquals(
            0f,
            BrowserScrollIndicatorPolicy.dragFraction(0.1f, -400f, 400f),
            0.0001f,
        )
    }

    @Test
    fun zeroTrackKeepsStartFraction() {
        assertEquals(
            0.3f,
            BrowserScrollIndicatorPolicy.dragFraction(0.3f, 90f, 0f),
            0.0001f,
        )
    }

    @Test
    fun handleStaysForFiveSeconds() {
        assertEquals(5_000L, BrowserScrollIndicatorPolicy.HIDE_AFTER_MS)
        assertEquals(5_000L, BrowserScrollBridge.HIDE_AFTER_MS)
    }
}
