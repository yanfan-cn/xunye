package io.legado.app.browser.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.legado.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URI
import java.util.UUID

data class BrowserTab(
    val id: String,
    val url: String?,
    val title: String,
    val incognito: Boolean,
    /** Last typed/search text (edit buffer); SPEC-125 idle omnibox shows [title]/host. */
    val omniboxLabel: String? = null,
    /**
     * SPEC-094: when true, show NTP even if [url] is set (user pressed back to home).
     * Keeps url/title so the tabs grid can restore the page.
     */
    val showHome: Boolean = false,
    /**
     * SPEC-125: bumped on explicit openUrlInActive navigation so Compose can force
     * loadUrl after park (must not confuse with in-page lastUrl "ahead of draft").
     */
    val navEpoch: Long = 0L,
    /** SPEC-282: locked tabs survive “close all”, but can still be closed by X/swipe. */
    val locked: Boolean = false,
)

/**
 * In-memory multi-tab MVP (SPEC-012/120/122).
 * Inactive tab AwContents are parked (not destroyed) so switch does not reload.
 * SPEC-122: optionally restore tab list across process death.
 */
object BrowserTabManager {
    @Volatile
    private var appContext: Context? = null

    private val _tabs = MutableStateFlow(
        listOf(BrowserTab(newId(), null, "", false, showHome = true)),
    )
    private val _activeId = MutableStateFlow(_tabs.value.first().id)

    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()
    val activeTabId: StateFlow<String> = _activeId.asStateFlow()

    /** SPEC-122: load persisted tabs when restore-on-launch is ON. Call once from App. */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        BrowserTabThumbnailStore.init(app)
        BrowserSessionHolder.init(app)
        // SPEC-278: must run before anything is queued; detects an abort inside the
        // previous restore and stops the replay loop that made the app unopenable.
        val guard = BrowserLaunchGuard.init(app)
        val chrome = BrowserChromePrefs(app)
        // SPEC-278: check the breaker first. BrowserLaunchGuard.init() turns the
        // preference off, so checking the preference first would shadow this branch.
        if (guard.disableRestore) {
            // SPEC-278 §7: after repeated crashes the page restore data *and* the
            // persisted tab list go, so the next launch starts from a clean startup page.
            BrowserTabWebStateStore.clear(app)
            BrowserTabPersist.clear(app)
            android.util.Log.w(
                "BrowserTabManager",
                "restore disabled after repeated crashes; launch state cleared",
            )
            return
        }
        if (!chrome.restoreSessionOnLaunch) {
            BrowserTabWebStateStore.clear(app)
            // User opted out: no restore attempt is pending, so drop any stale count.
            BrowserLaunchGuard.markSurvived()
            return
        }
        val restored = BrowserTabPersist.load(app)
        if (restored == null) {
            // SPEC-278: unreadable/absent tab list — drop leftovers so the next launch
            // cannot mix stale web-state files with a freshly created tab.
            BrowserTabWebStateStore.clear(app)
            return
        }
        val (list, active) = restored
        if (list.isEmpty()) return
        if (guard.skipRestore) {
            // SPEC-278 §7: one crash — keep the tab list, but every tab opens on the
            // startup page. No restoreState, no eager URL, no replayed address text.
            BrowserTabWebStateStore.clear(app)
            val reset = list.map {
                it.copy(url = null, title = "", omniboxLabel = null, showHome = true)
            }
            BrowserTabPersist.save(app, reset, active)
            android.util.Log.w(
                "BrowserTabManager",
                "restore skipped after crash; tabs reset to startup page",
            )
            _tabs.value = reset
            _activeId.value = active
            BrowserTabThumbnailStore.preloadFromDisk(reset.map { it.id })
            return
        }
        _tabs.value = list
        _activeId.value = active
        // SPEC-257: restore thumbnails from disk; queue eager load for active URL.
        BrowserTabThumbnailStore.preloadFromDisk(list.map { it.id })
        val activeTab = list.firstOrNull { it.id == active }
        val restoreUrl = activeTab?.url
        if (activeTab != null &&
            !activeTab.showHome &&
            !restoreUrl.isNullOrBlank() &&
            restoreUrl.startsWith("http")
        ) {
            // SPEC-278: sentinel first — if handing the snapshot to the kernel aborts
            // the process, the next launch knows and skips instead of repeating it.
            BrowserLaunchGuard.markRestoreQueued()
            // SPEC-267: prefer saved navigation Bundle (keeps back/forward); else loadUrl.
            val navState = BrowserTabWebStateStore.load(app, activeTab.id)
            if (navState != null) {
                BrowserSessionHolder.queueRestoreState(activeTab.id, navState)
                // Fallback URL only: attachTo drops it when the snapshot restores.
                BrowserSessionHolder.queueEagerLoad(activeTab.id, restoreUrl)
            } else {
                BrowserSessionHolder.queueEagerLoad(activeTab.id, restoreUrl)
            }
        }
    }

    fun activeTab(): BrowserTab? = _tabs.value.firstOrNull { it.id == _activeId.value }

    fun openUrlInActive(
        url: String,
        incognito: Boolean? = null,
        omniboxLabel: String? = null,
    ) {
        if (_tabs.value.isEmpty()) {
            openNewTab(url = url, incognito = incognito ?: false, select = true)
            val id = _activeId.value
            val label = omniboxLabel?.trim()?.takeIf { it.isNotEmpty() }
                ?: BrowserOmniboxLabel.fromSearchUrl(url)
            _tabs.update { list ->
                list.map {
                    if (it.id == id) {
                        it.copy(
                            omniboxLabel = label ?: it.omniboxLabel,
                            // Prefer host until page title arrives (SPEC-125).
                            title = displayTitle(null, url, label ?: it.title),
                            showHome = false,
                            navEpoch = it.navEpoch + 1L,
                        )
                    } else it
                }
            }
            persist()
            return
        }
        val id = _activeId.value
        // SPEC-129: leaving NTP — destroy parked host so next load is fresh (no flash A /
        // blank-after-clearHistory). Remount loads [url] via onReady.
        val wasHome = _tabs.value.firstOrNull { it.id == id }?.showHome == true
        if (wasHome) {
            BrowserSessionHolder.destroyKey(id)
            // SPEC-242: first pageFinished after NTP exit clears WebView history.
            BrowserSessionHolder.clearHistoryAfterNtpExit = true
        }
        val label = omniboxLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: BrowserOmniboxLabel.fromSearchUrl(url)
        _tabs.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        url = url,
                        title = displayTitle(null, url, label ?: it.title),
                        incognito = incognito ?: it.incognito,
                        omniboxLabel = label ?: it.omniboxLabel,
                        showHome = false,
                        navEpoch = it.navEpoch + 1L,
                    )
                } else it
            }
        }
        // SPEC-021: live session → load now (only if still attached; NTP path destroyed above).
        // SPEC-125: when parked/destroyed, remount onReady / LaunchedEffect(navEpoch) must load.
        if (BrowserSessionHolder.sessionKey == id) {
            BrowserSessionHolder.loadUrl(url)
        }
        persist()
    }

    /**
     * SPEC-282: user-initiated URL opens (search/bookmark/shortcut/history/scan/paste)
     * must not overwrite a page the user is reading. Only the sole untouched blank
     * home tab is reused, so the first search does not leave an empty tab behind.
     */
    fun openUserUrl(
        url: String,
        incognito: Boolean? = null,
        omniboxLabel: String? = null,
        /** SPEC-286: tablets keep the old “open in current tab” behavior. */
        reuseActiveTab: Boolean = reuseUserUrlInActiveTab(),
    ): String {
        if (reuseActiveTab) {
            openUrlInActive(url, incognito, omniboxLabel)
            return _activeId.value
        }
        val active = activeTab()
        if (!shouldOpenUserUrlInNewTab(_tabs.value, _activeId.value)) {
            openUrlInActive(url, incognito, omniboxLabel)
            return _activeId.value
        }
        val id = openNewTab(
            url = url,
            incognito = incognito ?: active?.incognito ?: false,
            select = true,
            omniboxLabel = omniboxLabel,
        )
        // New tabs are created with the target URL in metadata; the new session loads
        // it via onReady. Keep the search label visible in the idle address bar.
        return id
    }

    fun shouldOpenUserUrlInNewTab(
        tabs: List<BrowserTab> = _tabs.value,
        activeId: String = _activeId.value,
    ): Boolean {
        val active = tabs.firstOrNull { it.id == activeId } ?: return false
        val soleBlankHome = tabs.size == 1 && active.showHome && active.url.isNullOrBlank()
        return !soleBlankHome
    }

    /** SPEC-286: tablet (smallest width ≥600dp) reuses the current tab. */
    private fun reuseUserUrlInActiveTab(): Boolean =
        appContext?.let { BrowserFormFactor.isTablet(it) } ?: false

    fun setTabLocked(tabId: String, locked: Boolean) {
        if (_tabs.value.none { it.id == tabId }) return
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(locked = locked) else it }
        }
        persist()
    }

    fun toggleTabLocked(tabId: String): Boolean {
        val current = _tabs.value.firstOrNull { it.id == tabId } ?: return false
        val next = !current.locked
        setTabLocked(tabId, next)
        return next
    }

    fun openNewTab(
        url: String? = null,
        incognito: Boolean = false,
        select: Boolean = true,
        omniboxLabel: String? = null,
    ): String {
        val label = omniboxLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: BrowserOmniboxLabel.fromSearchUrl(url)
        val tab = BrowserTab(
            id = newId(),
            url = url,
            title = if (url.isNullOrBlank()) "" else displayTitle(null, url, label.orEmpty()),
            incognito = incognito,
            omniboxLabel = label,
            showHome = url.isNullOrBlank(),
        )
        _tabs.update { it + tab }
        if (select) {
            // SPEC-188: leaving current page context (new tab).
            BrowserMediaSessionHooks.notifyWebContextLeft()
            // SPEC-120: park previous tab session (do not destroy/reload).
            BrowserSessionHolder.parkActive()
            _activeId.value = tab.id
        }
        persist()
        return tab.id
    }

    fun switchTo(tabId: String) {
        if (_tabs.value.none { it.id == tabId }) return
        val already = _activeId.value == tabId
        if (!already) {
            // SPEC-188: switch tab → stop page/native video (听音频例外).
            BrowserMediaSessionHooks.notifyWebContextLeft()
            // SPEC-120: park instead of destroy — restore without network reload.
            BrowserSessionHolder.parkActive()
            _activeId.value = tabId
        }
        // SPEC-094: opening a tab from the grid restores the page when url is known.
        _tabs.update { list ->
            list.map {
                if (it.id == tabId && !it.url.isNullOrBlank()) it.copy(showHome = false) else it
            }
        }
        persist()
    }

    fun close(tabId: String) {
        val list = _tabs.value
        if (list.none { it.id == tabId }) return
        // SPEC-188: closing a tab leaves its media context.
        if (tabId == _activeId.value || list.size <= 1) {
            BrowserMediaSessionHooks.notifyWebContextLeft()
        }
        BrowserTabEmbeddedReaderStore.clear(tabId)
        BrowserTabThumbnailStore.remove(tabId)
        appContext?.let { BrowserTabWebStateStore.remove(it, tabId) }
        BrowserSessionHolder.destroyKey(tabId)
        if (list.size <= 1) {
            // SPEC-234: 不允许 0 标签——关最后一个后保底一个主页标签。
            resetToSingleHomeTab()
            return
        }
        val idx = list.indexOfFirst { it.id == tabId }
        val next = list.filterNot { it.id == tabId }
        _tabs.value = next
        if (_activeId.value == tabId) {
            val fallback = next.getOrNull(idx.coerceAtMost(next.lastIndex)) ?: next.first()
            BrowserSessionHolder.parkActive()
            _activeId.value = fallback.id
        }
        persist()
    }

    /**
     * SPEC-234: 重置为单个主页标签（取代 SPEC-053 的允许空列表）。
     * 清空全部会话/缩略图/内嵌净读存档后，保底一个「新标签页」（浏览器主页）。
     */
    private fun resetToSingleHomeTab() {
        BrowserMediaSessionHooks.notifyWebContextLeft()
        BrowserTabThumbnailStore.clear()
        BrowserTabEmbeddedReaderStore.clearAll()
        appContext?.let { BrowserTabWebStateStore.clear(it) }
        BrowserSessionHolder.destroy()
        val home = BrowserTab(newId(), null, "", false, showHome = true)
        _tabs.value = listOf(home)
        _activeId.value = home.id
        persist()
    }

    /** SPEC-234: 全部关闭后保底一个主页标签，计数不为 0。 */
    fun closeAll(keepLocked: Boolean = true): Boolean {
        val list = _tabs.value
        if (list.isEmpty()) return false
        val closable = if (keepLocked) list.filterNot { it.locked } else list
        if (closable.isEmpty()) {
            // SPEC-282: every tab is locked; keep them and tell the user instead of
            // leaving the close-all button looking broken.
            appContext?.let { ctx ->
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        ctx,
                        ctx.getString(R.string.x_browser_a_close_all_locked),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            return false
        }
        if (closable.size == list.size) {
            resetToSingleHomeTab()
            return true
        }
        val closedIds = closable.map { it.id }.toSet()
        val survivors = list.filter { it.id !in closedIds }
        val activeClosed = _activeId.value in closedIds
        if (activeClosed) {
            BrowserMediaSessionHooks.notifyWebContextLeft()
        }
        closable.forEach { tab ->
            BrowserTabEmbeddedReaderStore.clear(tab.id)
            BrowserTabThumbnailStore.remove(tab.id)
            appContext?.let { BrowserTabWebStateStore.remove(it, tab.id) }
            BrowserSessionHolder.destroyKey(tab.id)
        }
        _tabs.value = survivors
        if (activeClosed) {
            _activeId.value = survivors.first().id
        }
        persist()
        return true
    }

    /** SPEC-055/282: close only unlocked tabs in the given mode (常规 / 无痕 list). */
    fun closeAllOfMode(incognito: Boolean, keepLocked: Boolean = true): Boolean {
        val list = _tabs.value
        val closable = list.filter {
            it.incognito == incognito && (!keepLocked || !it.locked)
        }
        if (closable.isEmpty()) return false
        val closedIds = closable.map { it.id }.toSet()
        val next = list.filter { it.id !in closedIds }
        if (next.isEmpty()) {
            // SPEC-234: 全模式清空后保底一个主页标签。
            resetToSingleHomeTab()
            return true
        }
        val activeWasClosed = _activeId.value in closedIds
        if (activeWasClosed) {
            BrowserMediaSessionHooks.notifyWebContextLeft()
        }
        closable.forEach {
            BrowserTabEmbeddedReaderStore.clear(it.id)
            BrowserTabThumbnailStore.remove(it.id)
            appContext?.let { ctx -> BrowserTabWebStateStore.remove(ctx, it.id) }
            BrowserSessionHolder.destroyKey(it.id)
        }
        _tabs.value = next
        if (activeWasClosed) {
            _activeId.value = next.first().id
        }
        persist()
        return true
    }

    /**
     * Update URL/title for the active tab.
     * SPEC-267: when [sessionKey] is set, ignore callbacks that no longer match the active
     * tab / holder session (stops tablet rapid-switch from writing A’s URL onto B and
     * later `loadUrl`-clobbering parked pages).
     */
    fun updateActiveMeta(url: String, title: String, sessionKey: String? = null) {
        val id = _activeId.value
        if (sessionKey != null && sessionKey != id) return
        if (sessionKey != null) {
            val holderKey = BrowserSessionHolder.sessionKey
            if (holderKey != null && holderKey != sessionKey) return
        }
        _tabs.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        url = url.ifBlank { it.url },
                        title = displayTitle(title, url, it.title),
                        // Keep omniboxLabel (search text); never replace with page URL.
                        // Keep showHome — in-page updates while on NTP should not force session.
                    )
                } else it
            }
        }
        persist()
    }

    fun updateActiveOmniboxLabel(label: String) {
        val id = _activeId.value
        // SPEC-278: keep the in-memory draft on the same budget as the persisted one.
        val trimmed = BrowserInputLimits.clampPersistedLabel(label).orEmpty()
        _tabs.update { list ->
            list.map {
                if (it.id == id) it.copy(omniboxLabel = trimmed.ifEmpty { null }) else it
            }
        }
        persist()
    }

    fun setActiveIncognito(incognito: Boolean) {
        if (_tabs.value.isEmpty()) {
            openNewTab(url = null, incognito = incognito, select = true)
            return
        }
        val id = _activeId.value
        _tabs.update { list ->
            list.map { if (it.id == id) it.copy(incognito = incognito) else it }
        }
        persist()
    }

    /**
     * SPEC-094: return to NTP without wiping restorable url/title.
     * SPEC-100: do **not** destroy AwContents here — keep the page painted until the
     * session exit slide finishes, then call [releaseSessionHostIfParked].
     */
    fun clearActiveToNtp() {
        val id = _activeId.value
        if (id.isEmpty() || _tabs.value.none { it.id == id }) return
        // SPEC-188: back to NTP leaves the webpage.
        BrowserMediaSessionHooks.notifyWebContextLeft()
        _tabs.update { list ->
            list.map {
                if (it.id == id) it.copy(showHome = true) else it
            }
        }
        persist()
    }

    /**
     * SPEC-100/120: after NTP exit animation, park (not destroy) so returning to the
     * same tab does not reload. Destroy only when there is no active tab.
     */
    fun releaseSessionHostIfParked() {
        val tab = activeTab() ?: run {
            BrowserSessionHolder.destroy()
            return
        }
        if (!tab.showHome) return
        if (BrowserSessionHolder.sessionKey != null &&
            BrowserSessionHolder.sessionKey != tab.id
        ) {
            return
        }
        BrowserSessionHolder.parkActive()
    }

    /**
     * SPEC-097: web session chrome is showing (not NTP).
     * Used to hide the main app bottom bar only while a page is visible.
     */
    fun isWebSessionShowing(tab: BrowserTab?): Boolean =
        tab != null && !tab.showHome && !tab.url.isNullOrBlank()

    /** Label for tabs grid / strip. SPEC-267: NTP (`showHome`) uses [homeLabel]. */
    fun tabDisplayTitle(tab: BrowserTab, homeLabel: String = ""): String =
        if (tab.showHome) homeLabel else displayTitle(tab.title, tab.url, homeLabel)

    /**
     * SPEC-287: the tabs grid must identify the page even when the tab is temporarily
     * showing the home page. Title > host > "new tab".
     */
    fun tabGridTitle(tab: BrowserTab, homeLabel: String = ""): String =
        displayTitle(tab.title, tab.url, homeLabel)

    /**
     * SPEC-125: idle address bar / chrome label — page title, else host, else fallback.
     */
    fun pageDisplayLabel(title: String?, url: String?, fallback: String = ""): String =
        displayTitle(title, url, fallback)

    private fun persist() {
        val ctx = appContext ?: return
        if (!BrowserChromePrefs(ctx).restoreSessionOnLaunch) {
            BrowserTabPersist.clear(ctx)
            BrowserTabWebStateStore.clear(ctx)
            return
        }
        BrowserTabPersist.save(ctx, _tabs.value, _activeId.value)
    }

    private fun displayTitle(title: String?, url: String?, fallback: String): String {
        val t = title?.trim().orEmpty()
        if (t.isNotEmpty()) return t
        val u = url?.trim().orEmpty()
        if (u.isNotEmpty()) {
            val host = runCatching { URI(u).host?.removePrefix("www.") }.getOrNull()
            if (!host.isNullOrBlank()) return host
            return u.take(40)
        }
        return fallback.ifBlank { "" }
    }

    private fun newId(): String = UUID.randomUUID().toString()
}
