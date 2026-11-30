package io.legado.app.browser.engine

/**
 * SPEC-073: remember per-URL scrollY for history back/forward restore.
 */
object BrowserScrollMemory {
    private val scrollByUrl = LinkedHashMap<String, Int>(32, 0.75f, true)
    private const val MAX = 48

    @Volatile
    var pendingHistoryNavigation: Boolean = false

    /** SPEC-279 R3: while a history restore is running, ignore y=0 reports. */
    @Volatile
    private var restoringUrl: String? = null

    @Volatile
    private var restoringUntil: Long = 0L

    fun armRestore(url: String?) {
        val key = normalize(url) ?: return
        restoringUrl = key
        restoringUntil = System.currentTimeMillis() +
            BrowserScrollBridge.RESTORE_WINDOW_MS + 600L
    }

    fun markRestored() {
        restoringUrl = null
        restoringUntil = 0L
    }

    fun remember(url: String?, scrollY: Int) {
        val key = normalize(url) ?: return
        if (scrollY < 0) return
        if (scrollY == 0 &&
            key == restoringUrl &&
            System.currentTimeMillis() < restoringUntil
        ) {
            return
        }
        synchronized(scrollByUrl) {
            scrollByUrl[key] = scrollY
            while (scrollByUrl.size > MAX) {
                val first = scrollByUrl.keys.firstOrNull() ?: break
                scrollByUrl.remove(first)
            }
        }
    }

    fun recall(url: String?): Int? {
        val key = normalize(url) ?: return null
        synchronized(scrollByUrl) {
            return scrollByUrl[key] ?: scrollByUrl[key.substringBefore('#')]
        }
    }

    fun markHistoryNavigation() {
        pendingHistoryNavigation = true
    }

    fun consumeHistoryNavigation(): Boolean {
        val v = pendingHistoryNavigation
        pendingHistoryNavigation = false
        return v
    }

    private fun normalize(url: String?): String? {
        val u = url?.trim().orEmpty()
        if (u.isEmpty() || u == "about:blank") return null
        // SPEC-279: the same document should restore even when only the fragment differs.
        return u.substringBefore('#')
    }
}