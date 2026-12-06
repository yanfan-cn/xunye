package io.legado.app.help.storage

import android.app.Application
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * SPEC-307：引导页阅读的真实资产必须与语言一致。
 *
 * 曾经的缺陷是简体中文目录被拼成 `assets/…`（资产根下并不存在 `assets/` 子目录），
 * 于是简体中文永远回落到 `assets-en/`，界面中文、文档英文。这里直接读安装包内资产，
 * 用各语言文档的首行做断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LocalizedAssetsAssetTest {

    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun simplifiedChineseReadsSimplifiedDocuments() {
        assertTrue(
            LocalizedAssets.readText(app, "privacyPolicy.md", "zh")
                .startsWith("# 巡页 · 用户隐私协议"),
        )
        assertTrue(
            LocalizedAssets.readText(app, "onboardingFeatures.md", "zh")
                .startsWith("# 功能介绍"),
        )
    }

    @Test
    fun taiwanTraditionalReadsTraditionalDocuments() {
        assertTrue(
            LocalizedAssets.readText(app, "privacyPolicy.md", "tw")
                .startsWith("# 巡頁 · 使用者隱私協議"),
        )
        assertTrue(
            LocalizedAssets.readText(app, "onboardingFeatures.md", "tw")
                .startsWith("# 功能介紹"),
        )
    }

    @Test
    fun englishReadsEnglishDocuments() {
        assertTrue(
            LocalizedAssets.readText(app, "privacyPolicy.md", "en")
                .startsWith("# Xunye · Privacy Policy"),
        )
        assertTrue(
            LocalizedAssets.readText(app, "onboardingFeatures.md", "en")
                .startsWith("# Features"),
        )
    }

    @Test
    fun hongKongTraditionalDirectoryIsPackagedSeparately() {
        // HK 走自己的目录；语言解析见 LocalizedAssetsTest.hongKongTraditionalUsesHkAssets。
        val hk = app.assets.open("assets-zh-rHK/privacyPolicy.md")
            .bufferedReader()
            .use { it.readText() }
        assertTrue(hk.startsWith("# 巡頁 · 用户隱私協議"))
        assertTrue(hk.contains("隱私"))
    }
}
