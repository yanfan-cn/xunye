package io.legado.app.browser.engine

import kotlin.math.abs

/** SPEC-280: pure decisions for the fast-scroll handle. */
object BrowserScrollIndicatorPolicy {

    const val FAST_SCROLL_PX_PER_SEC = 1200

    /** Keep the handle visible for five seconds after the last fast scroll/drag. */
    const val HIDE_AFTER_MS = 5000L

    fun fraction(y: Int, max: Int): Float {
        if (max <= 0) return 0f
        return (y.toFloat() / max).coerceIn(0f, 1f)
    }

    fun isFast(velocityPxPerSec: Int): Boolean =
        abs(velocityPxPerSec) >= FAST_SCROLL_PX_PER_SEC

    fun shouldShow(velocityPxPerSec: Int, maxScroll: Int): Boolean =
        maxScroll > 0 && isFast(velocityPxPerSec)

    /**
     * Drag mapping: keep the grab offset, then move by the drag distance over
     * the actually draggable track (track height minus thumb height).
     */
    fun dragFraction(
        startFraction: Float,
        dragDistancePx: Float,
        draggableTrackPx: Float,
    ): Float {
        if (draggableTrackPx <= 0f) return startFraction.coerceIn(0f, 1f)
        return (startFraction + dragDistancePx / draggableTrackPx).coerceIn(0f, 1f)
    }
}
