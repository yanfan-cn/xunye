package io.legado.app.browser.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * SPEC-278/295: launch circuit breaker for "restore last page on startup".
 *
 * SPEC-278 wrote a sentinel only when a restore was queued and cleared it after
 * [SURVIVAL_DELAY_MS]. That missed native aborts in the WebView warm-up or after
 * the snapshot was handed over, which is why the original Xiaomi 15 / Honor 500
 * Pro report was not fixed. SPEC-295 reads the OS process-exit history on
 * Android 11+ as the primary crash signal and keeps the sentinel as a fallback
 * for older devices/OEMs.
 *
 * Two consecutive crashes (no normal launch in between) clear the tab session and
 * turn restore-on-launch off so the next launch always lands on the browser home.
 *
 * Only stage names and counters are stored — never URLs, titles or typed text.
 */
object BrowserLaunchGuard {

    const val STAGE_INIT = "init"
    const val STAGE_RESTORE_QUEUED = "restore_queued"
    const val STAGE_RESTORE_ATTEMPTED = "restore_attempted"
    const val STAGE_ALIVE = "alive"

    private const val TAG = "BrowserLaunchGuard"
    private const val PREFS = "browsesth_browser_launch_guard"
    private const val KEY_INFLIGHT = "restore_inflight"
    private const val KEY_STREAK = "restore_crash_streak"
    private const val KEY_STAGE = "last_stage"
    private const val KEY_NOTICE = "pending_notice"
    private const val KEY_LAST_EXIT_TS = "last_handled_exit_ts"

    private const val SURVIVAL_DELAY_MS = 5_000L

    enum class Notice { SKIPPED, DISABLED, CRASH_HOME }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var survivalScheduled = false

    /** SPEC-295: this launch is a recovery launch; do not create the warm-up WebView. */
    @Volatile
    private var suppressWarm = false

    fun shouldSuppressWarm(): Boolean = suppressWarm

    /**
     * Read + clear the sentinel and classify the previous process exit. Must run before
     * any restore is queued.
     * When [Decision.skipRestore] is true the caller must not load the previous
     * snapshot nor its URL.
     */
    fun init(context: Context): BrowserLaunchGuardCore.Decision {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousInflight = prefs.getBoolean(KEY_INFLIGHT, false)
        val previousStreak = prefs.getInt(KEY_STREAK, 0)
        // SPEC-295: on a fresh install/cleared data there is no baseline. Do not treat
        // old crash records from before this install as current consecutive crashes.
        val hasExitBaseline = prefs.contains(KEY_LAST_EXIT_TS)
        val lastExitTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
        val previousExit = if (hasExitBaseline) {
            BrowserExitHistory.classify(app, lastExitTs)
        } else {
            LaunchExit(LaunchExitKind.NONE)
        }
        val decision = BrowserLaunchGuardCore.decide(
            previousInflight = previousInflight,
            previousStreak = previousStreak,
            previousExit = previousExit.kind,
        )
        suppressWarm = decision.skipRestore || decision.disableRestore
        // SPEC-278: commit, not apply. The sentinel must be on disk before the restore
        // bundle is handed to the kernel; a native abort would otherwise lose the
        // write and the next launch would replay the same bad snapshot forever.
        val editor = prefs.edit()
            .putBoolean(KEY_INFLIGHT, false)
            .putInt(KEY_STREAK, decision.crashStreak)
            .putString(KEY_STAGE, STAGE_INIT)
        if (!hasExitBaseline) {
            editor.putLong(KEY_LAST_EXIT_TS, System.currentTimeMillis())
        } else if (previousExit.timestamp > 0L) {
            editor.putLong(KEY_LAST_EXIT_TS, previousExit.timestamp)
        }
        if (decision.skipRestore) {
            Log.w(TAG, "previous launch died during restore (streak=${decision.crashStreak})")
            editor.putString(KEY_NOTICE, Notice.SKIPPED.name)
        }
        if (decision.disableRestore) {
            runCatching { BrowserChromePrefs(app).restoreSessionOnLaunch = false }
            editor.putString(KEY_NOTICE, Notice.CRASH_HOME.name)
            Log.w(TAG, "crash loop: restore disabled and home forced")
        }
        runCatching { editor.commit() }
            .onFailure { Log.w(TAG, "init: commit failed: ${it.message}") }
        if (decision.disableRestore) scheduleSurvivalReset()
        return decision
    }

    /**
     * SPEC-295: if the home-forced launch stays alive, reset the streak so one later
     * crash does not immediately force home again.
     */
    private fun scheduleSurvivalReset() {
        if (survivalScheduled) return
        survivalScheduled = true
        runCatching { handler.postDelayed({ markSurvived() }, SURVIVAL_DELAY_MS) }
    }

    /** Call right before a restore is queued for the active tab. */
    fun markRestoreQueued() {
        val app = appContext ?: return
        // SPEC-278: synchronous write — this is the line that must survive a native abort.
        runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_INFLIGHT, true)
                .putString(KEY_STAGE, STAGE_RESTORE_QUEUED)
                .commit()
        }.onFailure { Log.w(TAG, "markRestoreQueued: commit failed: ${it.message}") }
    }

    /**
     * Call when the snapshot has been handed to the host. Survival is confirmed
     * after [SURVIVAL_DELAY_MS] so an immediate native abort still counts as a crash.
     */
    fun markRestoreAttempted() {
        val app = appContext ?: return
        runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_STAGE, STAGE_RESTORE_ATTEMPTED)
                .commit()
        }.onFailure { Log.w(TAG, "markRestoreAttempted: commit failed: ${it.message}") }
        if (survivalScheduled) return
        survivalScheduled = true
        runCatching { handler.postDelayed({ markSurvived() }, SURVIVAL_DELAY_MS) }
    }

    /** Clear the sentinel: this launch made it past the restore path. */
    fun markSurvived() {
        val app = appContext ?: return
        runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_INFLIGHT, false)
                .putInt(KEY_STREAK, 0)
                .putString(KEY_STAGE, STAGE_ALIVE)
                .commit()
        }.onFailure { Log.w(TAG, "markSurvived: commit failed: ${it.message}") }
    }

    /** One-shot notice for the UI; null when nothing must be shown. */
    fun consumeNotice(): Notice? {
        val app = appContext ?: return null
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_NOTICE, null) ?: return null
        runCatching { prefs.edit().remove(KEY_NOTICE).commit() }
        return runCatching { Notice.valueOf(raw) }.getOrNull()
    }

    /** Diagnostics only (local, no user content). */
    fun lastStage(): String? {
        val app = appContext ?: return null
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_STAGE, null)
    }
}

/** SPEC-278: pure decision table, JVM-testable without Android. */
object BrowserLaunchGuardCore {

    const val DISABLE_AFTER_CRASHES: Int = 2

    data class Decision(
        val skipRestore: Boolean,
        val disableRestore: Boolean,
        val crashStreak: Int,
    )

    /**
     * @param previousInflight sentinel left behind by the previous launch
     * @param previousStreak   consecutive crash count carried over
     * @param previousExit     SPEC-295: OS-reported exit of the previous process;
     *                         UNKNOWN keeps the old sentinel-only behavior.
     */
    fun decide(
        previousInflight: Boolean,
        previousStreak: Int,
        previousExit: LaunchExitKind = LaunchExitKind.UNKNOWN,
    ): Decision {
        val crashed = when (previousExit) {
            LaunchExitKind.CRASH -> true
            LaunchExitKind.NORMAL -> false
            // No new OS record since the last handled exit: fall back to the sentinel.
            LaunchExitKind.NONE -> previousInflight
            LaunchExitKind.UNKNOWN -> previousInflight
        }
        // A normal exit (user swipe / system reclaim / force stop) breaks the streak.
        // A skipped launch is not a successful restore: keep the count so a second
        // restore crash still escalates to "disable" (SPEC-278 AC-03). Only
        // markSurvived() — called after a restore actually succeeded — resets it.
        val streak = when {
            previousExit == LaunchExitKind.NORMAL -> 0
            crashed -> previousStreak + 1
            else -> previousStreak
        }
        return Decision(
            skipRestore = crashed,
            disableRestore = crashed && streak >= DISABLE_AFTER_CRASHES,
            crashStreak = streak,
        )
    }
}
