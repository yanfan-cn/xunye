package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-278: the launch circuit breaker. A restore that aborts the process must not be
 * replayed forever; two restore crashes without a successful restore in between also
 * switch the preference off.
 */
class BrowserLaunchGuardCoreTest {

    @Test
    fun cleanLaunchRestoresNormally() {
        val decision = BrowserLaunchGuardCore.decide(previousInflight = false, previousStreak = 0)
        assertFalse(decision.skipRestore)
        assertFalse(decision.disableRestore)
        assertEquals(0, decision.crashStreak)
    }

    /** The reported loop: the app died while restoring, so nothing may be replayed. */
    @Test
    fun crashDuringRestoreSkipsTheReplay() {
        val decision = BrowserLaunchGuardCore.decide(previousInflight = true, previousStreak = 0)
        assertTrue(decision.skipRestore)
        assertEquals(1, decision.crashStreak)
        assertFalse(decision.disableRestore)
    }

    /**
     * The skipped launch itself is not a successful restore. Keeping the count is
     * what makes a second restore crash reach the disable threshold.
     */
    @Test
    fun skippedLaunchKeepsTheCrashCount() {
        val decision = BrowserLaunchGuardCore.decide(previousInflight = false, previousStreak = 1)
        assertFalse(decision.skipRestore)
        assertFalse(decision.disableRestore)
        assertEquals(1, decision.crashStreak)
    }

    /**
     * AC-03 sequence: crash → skipped launch → restore crash again. The second crash
     * must disable restore even though a safe launch happened in between.
     */
    @Test
    fun secondRestoreCrashDisablesAfterSkippedLaunch() {
        val first = BrowserLaunchGuardCore.decide(previousInflight = true, previousStreak = 0)
        assertEquals(1, first.crashStreak)

        val skipped = BrowserLaunchGuardCore.decide(
            previousInflight = false,
            previousStreak = first.crashStreak,
        )
        assertFalse(skipped.skipRestore)
        assertFalse(skipped.disableRestore)
        assertEquals(1, skipped.crashStreak)

        val second = BrowserLaunchGuardCore.decide(
            previousInflight = true,
            previousStreak = skipped.crashStreak,
        )
        assertTrue(second.skipRestore)
        assertTrue(second.disableRestore)
        assertEquals(BrowserLaunchGuardCore.DISABLE_AFTER_CRASHES, second.crashStreak)
    }

    @Test
    fun streakAboveThresholdKeepsRestoreOff() {
        val decision = BrowserLaunchGuardCore.decide(previousInflight = true, previousStreak = 5)
        assertTrue(decision.skipRestore)
        assertTrue(decision.disableRestore)
    }

    /** A launch that did not crash must never disable restore by itself. */
    @Test
    fun nonCrashLaunchNeverDisablesByItself() {
        val decision = BrowserLaunchGuardCore.decide(previousInflight = false, previousStreak = 5)
        assertFalse(decision.skipRestore)
        assertFalse(decision.disableRestore)
    }
}
