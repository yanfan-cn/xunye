package io.legado.app.browser.engine

import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import io.legado.app.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * SPEC-049/071/119/221: remote favicon candidates.
 * Prefer site PNG + China-reachable resolvers; Google s2 last (often blocked).
 */
fun siteFaviconCandidates(pageUrl: String): List<String> {
    // SPEC-221: java.net.URI so JVM unit tests (no android.net.Uri) share the same path.
    val host = try {
        java.net.URI(pageUrl.trim()).host?.removePrefix("www.").orEmpty()
    } catch (_: Throwable) {
        ""
    }
    if (host.isBlank()) return emptyList()
    val origin = try {
        val u = java.net.URI(pageUrl.trim())
        val scheme = u.scheme?.takeIf { it == "http" || it == "https" } ?: "https"
        "$scheme://${u.host}"
    } catch (_: Throwable) {
        "https://$host"
    }
    return listOf(
        "$origin/apple-touch-icon.png",
        "$origin/apple-touch-icon-precomposed.png",
        "$origin/favicon.png",
        "https://favicon.yandex.net/favicon/v2/$host?size=120",
        "https://icons.duckduckgo.com/ip3/$host.ico",
        "$origin/favicon.ico",
        "https://$host/favicon.ico",
        "https://www.google.com/s2/favicons?sz=256&domain_url=$origin",
        "https://www.google.com/s2/favicons?sz=128&domain=$host",
    )
}

data class BrowserShortcut(
    val id: String,
    val title: String,
    val url: String,
) {
    fun host(): String = try {
        Uri.parse(url).host?.removePrefix("www.").orEmpty()
    } catch (_: Throwable) {
        ""
    }

    /** SPEC-049/071: try site icon, then public resolvers. */
    fun faviconCandidates(): List<String> = siteFaviconCandidates(url)

    fun faviconUrl(): String = faviconCandidates().firstOrNull().orEmpty()

    /** SPEC-117/160: bundled high-res icons; SPEC-196: matched by host so
     *  history / favorites / link menus share the same ability as NTP shortcuts. */
    @DrawableRes
    fun localIconRes(): Int? = BrowserShortcutStore.localIconResForHost(host())
}

/** Customizable NTP shortcuts (Chrome-like speed dial). */
class BrowserShortcutStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun list(): List<BrowserShortcut> {
        migrateDefaultsIfNeeded()
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrBlank()) return defaultShortcuts(appContext)
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        BrowserShortcut(
                            id = o.getString("id"),
                            title = o.optString("title"),
                            url = o.getString("url"),
                        ),
                    )
                }
            }
        } catch (_: Throwable) {
            defaultShortcuts(appContext)
        }
    }

    fun saveAll(items: List<BrowserShortcut>) {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("title", s.title)
                    .put("url", s.url),
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
        // SPEC-152: 通知在组合中的 NTP 立即重载（书签/收藏「添加至主页」无需重启可见）。
        version.value = System.currentTimeMillis()
    }

    fun upsert(item: BrowserShortcut) {
        val next = list().filterNot { it.id == item.id }.toMutableList()
        next.add(item)
        saveAll(next)
    }

    fun remove(id: String) {
        saveAll(list().filterNot { it.id == id })
    }

    /** SPEC-117 B1: force-replace defaults for installed users once. */
    fun migrateDefaultsIfNeeded() {
        if (!prefs.getBoolean(KEY_SPEC117, false)) {
            saveAll(defaultShortcuts(appContext))
            prefs.edit().putBoolean(KEY_SPEC117, true).apply()
        }
        // SPEC-160: append 巡页 default once without wiping user-edited shortcuts.
        migrateXunyeIfNeeded()
    }

    private fun migrateXunyeIfNeeded() {
        if (prefs.getBoolean(KEY_SPEC160_XUNYE, false)) return
        val current = listWithoutMigration()
        if (current.none { it.id == "xunye" }) {
            saveAll(current + xunyeShortcut(appContext))
        }
        prefs.edit().putBoolean(KEY_SPEC160_XUNYE, true).apply()
    }

    /** Read persisted list without running migrations (avoids recursion). */
    private fun listWithoutMigration(): List<BrowserShortcut> {
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrBlank()) return defaultShortcuts(appContext)
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        BrowserShortcut(
                            id = o.getString("id"),
                            title = o.optString("title"),
                            url = o.getString("url"),
                        ),
                    )
                }
            }
        } catch (_: Throwable) {
            defaultShortcuts(appContext)
        }
    }

    companion object {
        private const val PREFS = "browsesth_ntp_shortcuts"
        private const val KEY = "shortcuts"
        private const val KEY_SPEC117 = "shortcuts_spec117_v1"
        private const val KEY_SPEC160_XUNYE = "shortcuts_spec160_xunye_v1"

        /** SPEC-196: bundled high-res icons matched by domain (host or subdomain),
         *  shared by NTP shortcuts / history / favorites / link menus. */
        @DrawableRes
        fun localIconResForHost(host: String): Int? {
            val h = host.lowercase().removePrefix("www.")
            if (h.isBlank()) return null
            return when {
                h == "baidu.com" || h.endsWith(".baidu.com") -> R.drawable.ic_engine_baidu
                h == "bilibili.com" || h.endsWith(".bilibili.com") -> R.drawable.ic_shortcut_bilibili
                h == "rebang.open2hub.com" || h.endsWith(".rebang.open2hub.com") ->
                    R.drawable.ic_shortcut_rebang
                h == "ithome.com" || h.endsWith(".ithome.com") -> R.drawable.ic_shortcut_ithome
                h == "thepaper.cn" || h.endsWith(".thepaper.cn") -> R.drawable.ic_shortcut_thepaper
                h == "feijipan.com" || h.endsWith(".feijipan.com") -> R.drawable.ic_shortcut_xunye
                else -> null
            }
        }

        /** SPEC-152: 快捷书签变更版本号；NTP 订阅此流实现跨界面即时刷新。 */
        val version = kotlinx.coroutines.flow.MutableStateFlow(0L)

        fun xunyeShortcut(context: Context): BrowserShortcut = BrowserShortcut(
            id = "xunye",
            title = context.getString(R.string.x_engine_brand_xunye),
            url = "https://share.feijipan.com/u/xcUCqQCUN",
        )

        fun defaultShortcuts(context: Context): List<BrowserShortcut> = listOf(
            BrowserShortcut(
                "baidu",
                context.getString(R.string.x_engine_brand_baidu),
                "https://www.baidu.com/",
            ),
            BrowserShortcut(
                "bilibili",
                context.getString(R.string.x_engine_brand_bilibili),
                "https://m.bilibili.com/?uc_biz_str=OPT%3ABACK_BTN_STYLE%400%7COPT%3ATOOLBAR_STYLE%401",
            ),
            BrowserShortcut(
                "rebang",
                context.getString(R.string.x_engine_brand_trending),
                "https://rebang.open2hub.com",
            ),
            BrowserShortcut(
                "ithome",
                context.getString(R.string.x_engine_brand_ithome),
                "https://www.ithome.com/",
            ),
            BrowserShortcut(
                "thepaper",
                context.getString(R.string.x_engine_brand_thepaper),
                "https://www.thepaper.cn/",
            ),
            xunyeShortcut(context),
        )
    }
}
