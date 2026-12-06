package io.legado.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-294：无痕标签页分段的授权判定必须复用私密总开关与进程级解锁，
 * 不能在「每次验证」档位下把刚验证过的结果当成永久放行。
 */
class PrivateIncognitoTabsAccessTest {

    @Test
    fun masterSwitchOff_neverLocks() {
        val state = PrivateAccessState(
            isEnabled = false,
            hasPassword = true,
            incognitoTabsGranted = false,
        )
        assertTrue(state.isIncognitoTabsGranted())
    }

    @Test
    fun enabledWithoutGrant_locks() {
        val state = PrivateAccessState(
            isEnabled = true,
            hasPassword = true,
            incognitoTabsGranted = false,
        )
        assertFalse(state.isIncognitoTabsGranted())
    }

    @Test
    fun processUnlock_grants() {
        val state = PrivateAccessState(
            isEnabled = true,
            hasPassword = true,
            isUnlocked = true,
        )
        assertTrue(state.isIncognitoTabsGranted())
    }

    @Test
    fun everyTimeGrant_grantsOnlyWhenFlagSet() {
        val granted = PrivateAccessState(
            isEnabled = true,
            hasPassword = true,
            incognitoTabsGranted = true,
        )
        val revoked = granted.copy(incognitoTabsGranted = false)
        assertTrue(granted.isIncognitoTabsGranted())
        assertFalse(revoked.isIncognitoTabsGranted())
    }
}
