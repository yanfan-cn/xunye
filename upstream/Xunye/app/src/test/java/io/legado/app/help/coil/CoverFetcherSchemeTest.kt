package io.legado.app.help.coil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverFetcherSchemeTest {

    @Test
    fun pdfPageSchemeIsHandledByCoverFetcher() {
        // SPEC-291: without this the PDF branch in CoverFetcher.fetch() is dead code.
        assertTrue(isCoverFetcherSchemeSupported("pdf-page"))
    }

    @Test
    fun existingSchemesRemainSupported() {
        assertTrue(isCoverFetcherSchemeSupported("http"))
        assertTrue(isCoverFetcherSchemeSupported("https"))
        assertTrue(isCoverFetcherSchemeSupported("data"))
    }

    @Test
    fun unknownOrMissingSchemesAreRejected() {
        assertFalse(isCoverFetcherSchemeSupported(null))
        assertFalse(isCoverFetcherSchemeSupported(""))
        assertFalse(isCoverFetcherSchemeSupported("file"))
        assertFalse(isCoverFetcherSchemeSupported("content"))
    }
}
