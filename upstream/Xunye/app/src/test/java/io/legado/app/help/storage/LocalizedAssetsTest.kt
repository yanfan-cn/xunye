package io.legado.app.help.storage

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * SPEC-277: 文档目录必须跟随应用内语言（en / zh-Hans / zh-Hant-TW / zh-Hant-HK / 其他）。
 */
class LocalizedAssetsTest {

    @Test
    fun englishUsesEnglishAssets() {
        assertEquals("assets-en", LocalizedAssets.assetDirectory(Locale.ENGLISH))
    }

    @Test
    fun simplifiedChineseUsesBaseAssets() {
        assertEquals(
            "assets",
            LocalizedAssets.assetDirectory(Locale.SIMPLIFIED_CHINESE),
        )
    }

    @Test
    fun taiwanTraditionalUsesTwAssets() {
        assertEquals(
            "assets-zh-rTW",
            LocalizedAssets.assetDirectory(Locale.TRADITIONAL_CHINESE),
        )
    }

    @Test
    fun hongKongTraditionalUsesHkAssets() {
        assertEquals(
            "assets-zh-rHK",
            LocalizedAssets.assetDirectory(Locale("zh", "HK")),
        )
    }

    @Test
    fun otherLanguagesFallBackToEnglish() {
        assertEquals("assets-en", LocalizedAssets.assetDirectory(Locale.JAPANESE))
        assertEquals("assets-en", LocalizedAssets.assetDirectory(Locale.FRENCH))
    }

    @Test
    fun unknownLocaleHasNoDirectory() {
        assertNull(LocalizedAssets.assetDirectory(null))
    }

    @Test
    fun explicitAppLanguageMapsToLocale() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocalizedAssets.explicitLocale("zh"))
        assertEquals(Locale.TRADITIONAL_CHINESE, LocalizedAssets.explicitLocale("tw"))
        assertEquals(Locale.ENGLISH, LocalizedAssets.explicitLocale("en"))
        assertNull(LocalizedAssets.explicitLocale("auto"))
    }

    /**
     * 防止把 `zh-Hant` 脚本写成简体：Hant 且国家不是 HK 时走台湾目录。
     */
    @Test
    fun hantScriptWithoutCountryUsesTwAssets() {
        assertEquals(
            "assets-zh-rTW",
            LocalizedAssets.assetDirectory(Locale.forLanguageTag("zh-Hant")),
        )
    }
}
