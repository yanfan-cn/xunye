package io.legado.app.browser.engine

/**
 * SPEC-278: hard limits for address-bar / search input and for persisted tab text.
 *
 * Both crash reports (long paste → SIGSEGV in the kernel text layer, and the
 * "cannot enter the app at all" follow-up) come from unbounded user text reaching
 * `loadUrl` / SharedPreferences. The limits live here so the UI, the resolver and
 * the persistence layer share one source of truth and stay JVM-testable.
 */
object BrowserInputLimits {

    /**
     * Characters accepted by the omnibox / search field when submitting.
     * 2000 is far above realistic addresses/queries while still well below the
     * multi-KB pastes that crashed the kernel text layer (SPEC-278).
     */
    const val MAX_SUBMIT_CHARS: Int = 2000

    /** Characters kept in the persisted `omniboxLabel` (SharedPreferences). */
    const val MAX_PERSISTED_LABEL_CHARS: Int = 512

    /** Bytes allowed for one tab's persisted navigation Bundle. */
    const val MAX_NAV_STATE_BYTES: Int = 512 * 1024

    /** True when typed/pasted text must not be handed to `loadUrl` as-is. */
    fun exceedsSubmitLimit(text: CharSequence?): Boolean =
        (text?.length ?: 0) > MAX_SUBMIT_CHARS

    /**
     * Clamp incoming editor text to [MAX_SUBMIT_CHARS]; [clamped] tells the caller
     * whether it must show the "truncated" hint (never truncate silently).
     */
    fun clampSubmit(text: CharSequence?): ClampResult {
        val raw = text?.toString().orEmpty()
        if (raw.length <= MAX_SUBMIT_CHARS) return ClampResult(raw, clamped = false)
        return ClampResult(raw.substring(0, MAX_SUBMIT_CHARS), clamped = true)
    }

    /** Clamp a label before it is written to SharedPreferences. */
    fun clampPersistedLabel(label: String?): String? {
        val trimmed = label?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return if (trimmed.length <= MAX_PERSISTED_LABEL_CHARS) {
            trimmed
        } else {
            trimmed.substring(0, MAX_PERSISTED_LABEL_CHARS)
        }
    }

    /** A persisted URL longer than the submit limit is unusable — drop it. */
    fun usablePersistedUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > MAX_SUBMIT_CHARS) return null
        if (trimmed.contains('\n') || trimmed.contains('\r')) return null
        return trimmed
    }

    data class ClampResult(val text: String, val clamped: Boolean)
}
