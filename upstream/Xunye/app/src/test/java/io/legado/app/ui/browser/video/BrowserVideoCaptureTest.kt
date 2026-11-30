package io.legado.app.ui.browser.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserVideoCaptureTest {
    @Test
    fun keepsRatioAndCapsLongEdge() {
        assertEquals(1920 to 1080, BrowserVideoCapture.fitWithin(1920, 1080, 2560))
        assertEquals(2560 to 1440, BrowserVideoCapture.fitWithin(3840, 2160, 2560))
        assertEquals(1440 to 2560, BrowserVideoCapture.fitWithin(2160, 3840, 2560))
    }

    @Test
    fun rejectsUnknownGeometry() {
        assertNull(BrowserVideoCapture.fitWithin(0, 1080, 2560))
        assertNull(BrowserVideoCapture.fitWithin(1920, -1, 2560))
    }
}
