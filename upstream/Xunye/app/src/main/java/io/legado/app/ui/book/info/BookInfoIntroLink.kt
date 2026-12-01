package io.legado.app.ui.book.info

/**
 * SPEC-288: a web-source book stores its page URL as plain intro text. Only a single
 * http(s) URL is turned into a tappable in-app browser link; ordinary prose stays text.
 */
internal fun bookIntroWebLink(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.any { it.isWhitespace() }) return null
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return null
    }
    if (trimmed.length > 4096) return null
    return trimmed
}
