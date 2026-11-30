package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-273: Android 8 (API 26/27) must not see or select Bergamot. */
class TranslationSupportTest {

    @Test
    fun bergamotOnlyAvailableFromApi28() {
        assertFalse(TranslationConstants.isBergamotSupported(26))
        assertFalse(TranslationConstants.isBergamotSupported(27))
        assertTrue(TranslationConstants.isBergamotSupported(28))
        assertTrue(TranslationConstants.isBergamotSupported(34))
    }

    @Test
    fun android8ProviderEntriesExcludeBergamot() {
        val values = TranslationConstants.providerEntries(26).map { it.first }
        assertFalse(values.contains(TranslationConstants.PROVIDER_BERGAMOT))
        assertEquals(
            listOf(TranslationConstants.PROVIDER_APP_AI, TranslationConstants.PROVIDER_GOOGLE),
            values,
        )
    }

    @Test
    fun api28ProviderEntriesKeepCurrentOrder() {
        val entries = TranslationConstants.providerEntries(28)
        assertEquals(TranslationConstants.providerValues, entries.map { it.first })
        assertEquals(TranslationConstants.providerDisplayNames, entries.map { it.second })
    }
}
