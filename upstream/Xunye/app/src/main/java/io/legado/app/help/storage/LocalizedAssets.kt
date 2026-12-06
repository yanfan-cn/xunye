package io.legado.app.help.storage

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import java.io.InputStream
import java.util.Locale

/**
 * SPEC-274/277/307: user-visible assets (legal / onboarding / help) are shipped per language.
 * Paths below are relative to the APK's assets root (`AssetManager.open()` argument):
 * - 简体中文（源）    : 就在 assets 根目录，读取路径直接是 `privacyPolicy.md`（不是 `assets/…`）
 * - `assets-en/`      : English
 * - `assets-zh-rTW/`  : Traditional Chinese (Taiwan)
 * - `assets-zh-rHK/`  : Traditional Chinese (Hong Kong)
 *
 * Android has no locale-qualified asset folders, so resolve manually. The in-app language
 * ([AppCompatDelegate.getApplicationLocales]) wins over the system locale — switching the
 * language must switch the documents immediately, without waiting for a resources refresh.
 */
object LocalizedAssets {

    fun readText(context: Context, fileName: String): String =
        readText(context, fileName, language = null)

    /**
     * SPEC-287: resolve against the in-app language directly. Onboarding must not wait for
     * the platform locale to refresh (it can still be the system locale right after a pick).
     * `null`/`auto` keeps the platform/system fallback used by other callers.
     */
    fun readText(context: Context, fileName: String, language: String?): String =
        open(context, fileName, language)?.bufferedReader()?.use { it.readText() }.orEmpty()

    fun open(context: Context, fileName: String): InputStream? =
        open(context, fileName, language = null)

    fun open(context: Context, fileName: String, language: String?): InputStream? {
        for (path in candidates(context, fileName, language)) {
            runCatching { return context.assets.open(path) }
        }
        return null
    }

    internal fun candidates(context: Context, fileName: String): List<String> =
        candidates(context, fileName, language = null)

    internal fun candidates(
        context: Context,
        fileName: String,
        language: String?,
    ): List<String> {
        val directory = assetDirectory(
            explicitLocale(language) ?: effectiveLocale(context),
        )
        return candidatePaths(fileName, directory)
    }

    /** SPEC-287: explicit app language wins; `auto`/unknown falls back to platform. */
    internal fun explicitLocale(language: String?): Locale? = when (language) {
        "zh" -> Locale.SIMPLIFIED_CHINESE
        "tw" -> Locale.TRADITIONAL_CHINESE
        "en" -> Locale.ENGLISH
        else -> null
    }

    internal fun candidatePaths(fileName: String, directory: String?): List<String> =
        buildList {
            if (directory != null) add(assetPath(directory, fileName))
            // 旧包没有繁体目录：先回落简体原文，再回落英文译文。
            if (directory != null && directory != BASE) add(assetPath(BASE, fileName))
            if (directory != EN) add("$EN/$fileName")
        }

    /**
     * SPEC-307: [BASE] 是 assets 根目录（空串）。`AssetManager.open()` 的入参相对
     * assets 根，拼成 `assets/…` 会去找不存在的 `assets/assets/…`，简体中文文档
     * 于是永远回落到英文。
     */
    private fun assetPath(directory: String, fileName: String): String =
        if (directory.isEmpty()) fileName else "$directory/$fileName"

    private fun effectiveLocale(context: Context): Locale? {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        if (!appLocales.isEmpty) return appLocales[0]
        return runCatching { context.resources.configuration.locales[0] }.getOrNull()
    }

    /** 语言 → assets 目录；`null` 表示未识别（调用方仍会回落英文）。 */
    internal fun assetDirectory(locale: Locale?): String? {
        if (locale == null) return null
        return when {
            locale.language.equals("zh", ignoreCase = true) -> when {
                isTraditional(locale) && locale.country.equals("HK", ignoreCase = true) -> HK
                isTraditional(locale) -> TW
                else -> BASE
            }

            locale.language.equals("en", ignoreCase = true) -> EN
            // 非中文一律英文（与界面语言回退规则一致）。
            else -> EN
        }
    }

    private fun isTraditional(locale: Locale): Boolean =
        locale.country.equals("TW", ignoreCase = true) ||
                locale.country.equals("HK", ignoreCase = true) ||
                locale.script.equals("Hant", ignoreCase = true)

    /** 简体中文文档直接放在 assets 根目录（SPEC-274/307）。 */
    private const val BASE = ""
    private const val EN = "assets-en"
    private const val TW = "assets-zh-rTW"
    private const val HK = "assets-zh-rHK"
}
