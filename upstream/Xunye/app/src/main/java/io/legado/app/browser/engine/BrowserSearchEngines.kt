package io.legado.app.browser.engine

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.legado.app.R
import splitties.init.appCtx

enum class BrowserSearchEngine(
    val id: String,
    @StringRes val labelRes: Int,
    val searchUrlPrefix: String,
    val homeUrl: String,
    @DrawableRes val logoRes: Int,
) {
    Baidu(
        "baidu",
        R.string.x_engine_brand_baidu,
        "https://www.baidu.com/s?wd=",
        "https://www.baidu.com/",
        R.drawable.ic_engine_baidu,
    ),
    Bing(
        "bing",
        R.string.x_engine_brand_bing,
        "https://www.bing.com/search?q=",
        "https://www.bing.com/",
        R.drawable.ic_engine_bing,
    ),
    Google(
        "google",
        R.string.x_engine_brand_google,
        "https://www.google.com/search?q=",
        "https://www.google.com/",
        R.drawable.ic_engine_google,
    ),
    Sogou(
        "sogou",
        R.string.x_engine_brand_sogou,
        "https://www.sogou.com/web?query=",
        "https://www.sogou.com/",
        R.drawable.ic_engine_sogou,
    ),
    Douyin(
        "douyin",
        R.string.x_engine_brand_douyin,
        "https://www.douyin.com/search/",
        "https://www.douyin.com/",
        R.drawable.ic_engine_douyin,
    ),
    So360(
        "360",
        R.string.x_engine_brand_so360,
        "https://www.so.com/s?q=",
        "https://www.so.com/",
        R.drawable.ic_engine_360,
    ),
    ;

    val displayName: String get() = appCtx.getString(labelRes)

    fun buildSearchUrl(query: String): String {
        val q = query.trim()
        return when (this) {
            Douyin -> searchUrlPrefix + Uri.encode(q)
            else -> searchUrlPrefix + Uri.encode(q)
        }
    }

    companion object {
        fun fromId(id: String?): BrowserSearchEngine =
            entries.firstOrNull { it.id == id } ?: Baidu
    }
}

/** Resolve address-bar input to a navigable URL using the selected engine. */
fun resolveBrowserNavigationInput(raw: String, engine: BrowserSearchEngine): String {
    // SPEC-278: an overlong paste must never become a search query or URL — a multi-MB
    // URL is what took the kernel (and the persisted tab JSON) down on the user's device.
    if (BrowserInputLimits.exceedsSubmitLimit(raw)) return ""
    val input = raw.trim()
    if (input.isEmpty()) return ""
    if (input.startsWith("http://") || input.startsWith("https://") || input.startsWith("about:")) {
        return input
    }
    val looksLikeHost = input.contains('.') && !input.contains(' ') &&
        !input.startsWith("?") && input.count { it == ' ' } == 0
    if (looksLikeHost) {
        return "https://$input"
    }
    return engine.buildSearchUrl(input)
}
