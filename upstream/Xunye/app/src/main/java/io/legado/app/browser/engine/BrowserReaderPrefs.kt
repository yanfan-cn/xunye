package io.legado.app.browser.engine

import android.content.Context
import androidx.annotation.StringRes
import io.legado.app.R
import splitties.init.appCtx

/**
 * Browser → reader auto-open policy (SPEC-015).
 * Default [TriggerMode.Manual].
 */
class BrowserReaderPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var triggerMode: TriggerMode
        get() = TriggerMode.fromStorage(prefs.getString(KEY_TRIGGER, TriggerMode.Manual.storage))
        set(value) = prefs.edit().putString(KEY_TRIGGER, value.storage).apply()

    /** SPEC-042/113: open browser ephemeral novel with translationMode; default off. */
    var autoTranslateOnOpen: Boolean
        get() = prefs.getBoolean(KEY_AUTO_TRANSLATE, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_TRANSLATE, value).apply()

    /**
     * SPEC-217/220: 「极致净化」— stronger article-root / DOM chrome skip when extracting.
     * Default **on** (SPEC-220); users who previously wrote false stay off.
     * Line-level [WebArticleChromeFilter] always runs.
     */
    var strongContentExtract: Boolean
        get() = prefs.getBoolean(KEY_STRONG_EXTRACT, true)
        set(value) = prefs.edit().putBoolean(KEY_STRONG_EXTRACT, value).apply()

    enum class TriggerMode(val storage: String, @StringRes val labelRes: Int) {
        Manual("manual", R.string.x_engine_trigger_manual),
        AutoDetect("auto_detect", R.string.x_engine_trigger_auto_detect),
        SiteAuto("site_auto", R.string.x_engine_trigger_site_auto),
        ;

        val label: String get() = appCtx.getString(labelRes)

        companion object {
            fun fromStorage(raw: String?): TriggerMode =
                entries.firstOrNull { it.storage == raw } ?: Manual
        }
    }

    companion object {
        private const val PREFS = "browsesth_browser_reader"
        private const val KEY_TRIGGER = "trigger_mode"
        private const val KEY_AUTO_TRANSLATE = "auto_translate_on_open"
        private const val KEY_STRONG_EXTRACT = "strong_content_extract"

        /** Heuristic paths for [TriggerMode.SiteAuto]. */
        fun looksLikeReaderSite(url: String): Boolean {
            val u = url.lowercase()
            if (!u.startsWith("http")) return false
            val keys = listOf(
                "/chapter", "/chapters", "/comic", "/manga", "/manhua", "/manhwa",
                "/novel", "/xiaoshuo", "/book/", "/read/", "/viewer", "/episode",
                "read.php", "chapter.php", "comic.php",
            )
            return keys.any { u.contains(it) }
        }
    }
}
