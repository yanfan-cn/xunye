package io.legado.app.help.storage

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import java.io.InputStream
import java.util.Locale

/**
 * SPEC-274/277: user-visible assets (legal / onboarding / help) are shipped per language:
 * - `assets/`         : Simplified Chinese (source)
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
        open(context, fileName)?.bufferedReader()?.use { it.readText() }.orEmpty()

    fun open(context: Context, fileName: String): InputStream? {
        for (path in candidates(context, fileName)) {
            runCatching { return context.assets.open(path) }
        }
        return null
    }

    internal fun candidates(context: Context, fileName: String): List<String> {
        val directory = assetDirectory(effectiveLocale(context))
        return buildList {
            if (directory != null) add("$directory/$fileName")
            // 旧包没有繁体目录：先回落简体原文，再回落英文译文。
            if (directory != null && directory != BASE) add("$BASE/$fileName")
            if (directory != EN) add("$EN/$fileName")
        }
    }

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

    private const val BASE = "assets"
    private const val EN = "assets-en"
    private const val TW = "assets-zh-rTW"
    private const val HK = "assets-zh-rHK"
}
