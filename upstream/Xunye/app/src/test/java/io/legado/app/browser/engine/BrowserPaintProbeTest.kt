package io.legado.app.browser.engine

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserPaintProbeTest {

    /** Chromium 把 JS 字符串结果包成 JSON 字符串字面量，这是真机回调的样子。 */
    private fun quoted(json: String): String = "\"" + json.replace("\"", "\\\"") + "\""

    @Test
    fun longDocumentCountsAsContent() {
        assertTrue(
            BrowserPaintProbe.hasContent(
                quoted("""{"r":"complete","sh":1200,"t":40,"m":0}"""),
            ),
        )
    }

    @Test
    fun mediaOnlyPageCountsAsContent() {
        assertTrue(
            BrowserPaintProbe.hasContent(
                quoted("""{"r":"complete","sh":120,"t":3,"m":1}"""),
            ),
        )
    }

    @Test
    fun nearlyEmptyDocumentHasNoContent() {
        assertFalse(
            BrowserPaintProbe.hasContent(
                quoted("""{"r":"complete","sh":100,"t":5,"m":0}"""),
            ),
        )
    }

    @Test
    fun loadingDocumentHasNoContent() {
        assertFalse(
            BrowserPaintProbe.hasContent(
                quoted("""{"r":"loading","sh":2000,"t":900,"m":1}"""),
            ),
        )
    }

    @Test
    fun unquotedJsonObjectIsAccepted() {
        assertTrue(
            BrowserPaintProbe.hasContent("""{"r":"complete","sh":900,"t":10,"m":0}"""),
        )
    }

    @Test
    fun garbageIsNotContent() {
        assertFalse(BrowserPaintProbe.hasContent(null))
        assertFalse(BrowserPaintProbe.hasContent(""))
        assertFalse(BrowserPaintProbe.hasContent("null"))
        assertFalse(BrowserPaintProbe.hasContent("not-json"))
    }
}
