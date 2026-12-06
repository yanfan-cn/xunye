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
        // SPEC-307: 简体中文文档在 assets 根目录，目录名为空串而不是 "assets"。
        assertEquals(
            "",
            LocalizedAssets.assetDirectory(Locale.SIMPLIFIED_CHINESE),
        )
    }

    @Test
    fun simplifiedChineseCandidateIsRootFile() {
        // 回归点：曾拼成 "assets/privacyPolicy.md"（不存在的 assets/assets/…）→ 回落英文。
        assertEquals(
            listOf("privacyPolicy.md", "assets-en/privacyPolicy.md"),
            LocalizedAssets.candidatePaths("privacyPolicy.md", directory = ""),
        )
    }

    @Test
    fun traditionalChineseCandidatesFallBackToSimplifiedThenEnglish() {
        assertEquals(
            listOf(
                "assets-zh-rTW/privacyPolicy.md",
                "privacyPolicy.md",
                "assets-en/privacyPolicy.md",
            ),
            LocalizedAssets.candidatePaths("privacyPolicy.md", "assets-zh-rTW"),
        )
        assertEquals(
            listOf(
                "assets-zh-rHK/privacyPolicy.md",
                "privacyPolicy.md",
                "assets-en/privacyPolicy.md",
            ),
            LocalizedAssets.candidatePaths("privacyPolicy.md", "assets-zh-rHK"),
        )
    }

    @Test
    fun englishCandidatesFallBackToSimplified() {
        assertEquals(
            listOf("assets-en/privacyPolicy.md", "privacyPolicy.md"),
            LocalizedAssets.candidatePaths("privacyPolicy.md", "assets-en"),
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
