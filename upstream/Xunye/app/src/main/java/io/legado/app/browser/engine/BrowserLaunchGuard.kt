package io.legado.app.browser.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * SPEC-278: launch circuit breaker for "restore last page on startup".
 *
 * Why: a navigation Bundle that the kernel cannot restore may abort the process
 * (native crash — not catchable by `runCatching`). Nothing deleted the bad file,
 * so every cold start replayed it and the user could never open the app again.
 *
 * Rule: a sentinel is written when this process queues a restore and cleared once
 * the app has survived [SURVIVAL_DELAY_MS]. If the sentinel is still set on the
 * next launch, the previous launch died inside the restore path, so this launch
 * skips page restore entirely, drops the bad snapshot and tells the user once.
 * Two restore crashes without a successful restore in between switch the restore
 * preference off (user can re-enable).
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

    private const val SURVIVAL_DELAY_MS = 5_000L

    enum class Notice { SKIPPED, DISABLED }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var survivalScheduled = false

    /**
     * Read + clear the sentinel. Must run before any restore is queued.
     * When [Decision.skipRestore] is true the caller must not load the previous
     * snapshot nor its URL.
     */
    fun init(context: Context): BrowserLaunchGuardCore.Decision {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousInflight = prefs.getBoolean(KEY_INFLIGHT, false)
        val previousStreak = prefs.getInt(KEY_STREAK, 0)
        val decision = BrowserLaunchGuardCore.decide(previousInflight, previousStreak)
        // SPEC-278: commit, not apply. The sentinel must be on disk before the restore
        // bundle is handed to the kernel; a native abort would otherwise lose the
        // write and the next launch would replay the same bad snapshot forever.
        val editor = prefs.edit()
            .putBoolean(KEY_INFLIGHT, false)
            .putInt(KEY_STREAK, decision.crashStreak)
            .putString(KEY_STAGE, STAGE_INIT)
        if (decision.skipRestore) {
            Log.w(TAG, "previous launch died during restore (streak=${decision.crashStreak})")
            editor.putString(KEY_NOTICE, Notice.SKIPPED.name)
        }
        if (decision.disableRestore) {
            runCatching { BrowserChromePrefs(app).restoreSessionOnLaunch = false }
            editor.putString(KEY_NOTICE, Notice.DISABLED.name)
            Log.w(TAG, "restore-on-launch disabled after repeated crashes")
        }
        runCatching { editor.commit() }
            .onFailure { Log.w(TAG, "init: commit failed: ${it.message}") }
        return decision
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
     */
    fun decide(previousInflight: Boolean, previousStreak: Int): Decision {
        // A skipped launch is not a successful restore: keep the count so a second
        // restore crash still escalates to "disable" (SPEC-278 AC-03). Only
        // markSurvived() — called after a restore actually succeeded — resets it.
        val streak = if (previousInflight) previousStreak + 1 else previousStreak
        return Decision(
            skipRestore = previousInflight,
            disableRestore = previousInflight && streak >= DISABLE_AFTER_CRASHES,
            crashStreak = streak,
        )
    }
}
