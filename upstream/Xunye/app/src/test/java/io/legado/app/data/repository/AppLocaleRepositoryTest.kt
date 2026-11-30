package io.legado.app.data.repository

import androidx.core.os.LocaleListCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Application
import java.util.Locale

/**
 * SPEC-275 AC-08：语言默认「跟随系统」，仅简体/繁体中文与英文被识别，其余系统语言回退英文。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppLocaleRepositoryTest {

    private class FakePlatform(
        var locales: LocaleListCompat = LocaleListCompat.getEmptyLocaleList(),
    ) : AppLocalePlatform {
        override fun getApplicationLocales(): LocaleListCompat = locales

        override fun setApplicationLocales(locales: LocaleListCompat) {
            this.locales = locales
        }
    }

    private fun repository(
        platform: FakePlatform,
        persisted: String? = null,
    ): AppLocaleRepository {
        var stored = persisted
        return AppLocaleRepository(
            platform = platform,
            persistLanguage = { stored = it },
            readPersistedLanguage = { stored },
        )
    }

    @Test
    fun defaultIsFollowSystem() {
        val repo = repository(FakePlatform())
        assertEquals("auto", repo.currentLanguage)
        assertTrue(localeListForLanguage("auto").isEmpty)
    }

    @Test
    fun systemChineseMapsToChinese() {
        assertEquals("zh", languageForLocaleList(LocaleListCompat.create(Locale.SIMPLIFIED_CHINESE)))
        assertEquals("tw", languageForLocaleList(LocaleListCompat.create(Locale.TRADITIONAL_CHINESE)))
        assertEquals("tw", languageForLocaleList(LocaleListCompat.create(Locale.forLanguageTag("zh-Hant"))))
        assertEquals("tw", languageForLocaleList(LocaleListCompat.create(Locale.forLanguageTag("zh-HK"))))
    }

    @Test
    fun systemEnglishMapsToEnglishAndOtherLanguagesFallBackToAuto() {
        assertEquals("en", languageForLocaleList(LocaleListCompat.create(Locale.ENGLISH)))
        // 非中文/英文系统语言 → auto（资源层回退 values/ 即英文）。
        assertEquals("auto", languageForLocaleList(LocaleListCompat.create(Locale.JAPANESE)))
        assertEquals("auto", languageForLocaleList(LocaleListCompat.create(Locale.FRENCH)))
    }

    @Test
    fun setLanguageAppliesPlatformLocales() {
        val platform = FakePlatform()
        val repo = repository(platform)

        repo.setLanguage("en")
        assertEquals("en", repo.currentLanguage)
        assertEquals("en", platform.locales[0]?.language)

        repo.setLanguage("tw")
        assertEquals("tw", repo.currentLanguage)
        assertEquals("tw", languageForLocaleList(platform.locales))

        repo.setLanguage("auto")
        assertEquals("auto", repo.currentLanguage)
        assertTrue(platform.locales.isEmpty)
    }

    @Test
    fun unknownStoredLanguageNormalizesToAuto() {
        val repo = repository(FakePlatform(), persisted = "de")
        assertEquals("auto", repo.currentLanguage)
    }
}
