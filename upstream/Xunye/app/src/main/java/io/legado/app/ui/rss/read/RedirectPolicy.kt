package io.legado.app.ui.rss.read

import io.legado.app.R

enum class RedirectPolicy {
    ALLOW_ALL,
    ASK_ALWAYS,
    ASK_CROSS_ORIGIN,
    BLOCK_CROSS_ORIGIN,
    BLOCK_ALL,
    ASK_SAME_DOMAIN_BLOCK_CROSS;

    companion object {
        fun fromString(value: String?): RedirectPolicy {
            return entries.find { it.name.equals(value, ignoreCase = true) } ?: ALLOW_ALL
        }
    }
}

fun RedirectPolicy.titleRes(): Int {
    return when (this) {
        RedirectPolicy.ALLOW_ALL -> R.string.x_rss_redirect_allow_all
        RedirectPolicy.ASK_ALWAYS -> R.string.x_rss_redirect_ask_always
        RedirectPolicy.ASK_CROSS_ORIGIN -> R.string.x_rss_redirect_ask_cross_origin
        RedirectPolicy.ASK_SAME_DOMAIN_BLOCK_CROSS ->
            R.string.x_rss_redirect_ask_same_domain_block_cross

        RedirectPolicy.BLOCK_CROSS_ORIGIN -> R.string.x_rss_redirect_block_cross_origin
        RedirectPolicy.BLOCK_ALL -> R.string.x_rss_redirect_block_all
    }
}
