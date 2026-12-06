package io.legado.app.browser.engine

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log

/** SPEC-295: how the previous process left, as reported by the OS. */
enum class LaunchExitKind {
    /** Previous process ended by crash / native crash / ANR. */
    CRASH,

    /** Previous process ended normally (user swipe, system reclaim, force stop, update). */
    NORMAL,

    /** No new exit record since the last handled timestamp. */
    NONE,

    /** API too old or the OEM refused to expose the history. */
    UNKNOWN,
}

data class LaunchExit(
    val kind: LaunchExitKind,
    /** Wall-clock time of the exit record, 0 when [kind] is NONE/UNKNOWN. */
    val timestamp: Long = 0L,
)

/**
 * SPEC-295: read the OS-maintained process exit history for this package.
 *
 * Why not only the restore sentinel: the native abort can happen in the WebView
 * warm-up or after the snapshot was already handed over, by which time the old
 * 5-second sentinel was cleared. The OS record survives the process and catches
 * those cases.
 */
object BrowserExitHistory {
    private const val TAG = "BrowserExitHistory"
    private const val MAX_RECORDS = 8

    /**
     * @param afterTimestamp only records newer than this are considered; this prevents
     * counting the same crash again on every following launch.
     */
    fun classify(context: Context, afterTimestamp: Long): LaunchExit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return LaunchExit(LaunchExitKind.UNKNOWN)
        }
        val activityManager = runCatching {
            context.getSystemService(ActivityManager::class.java)
        }.getOrNull() ?: return LaunchExit(LaunchExitKind.UNKNOWN)

        val records = runCatching {
            activityManager.getHistoricalProcessExitReasons(
                context.packageName,
                0,
                MAX_RECORDS,
            )
        }.getOrElse {
            Log.w(TAG, "read exit history failed: ${it.message}")
            return LaunchExit(LaunchExitKind.UNKNOWN)
        }
        if (records.isEmpty()) return LaunchExit(LaunchExitKind.NONE)

        val newest = records.asSequence()
            .filter { it.pid != Process.myPid() }
            .filter { it.timestamp > afterTimestamp }
            .maxByOrNull { it.timestamp }
            ?: return LaunchExit(LaunchExitKind.NONE)

        val crashed = newest.reason == ApplicationExitInfo.REASON_CRASH ||
            newest.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
            newest.reason == ApplicationExitInfo.REASON_ANR
        return LaunchExit(
            kind = if (crashed) LaunchExitKind.CRASH else LaunchExitKind.NORMAL,
            timestamp = newest.timestamp,
        )
    }
}
