package io.legado.app.browser.engine

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * SPEC-309：平板「启动时恢复上次浏览页面」默认开，手机默认关；用户显式选择优先。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BrowserChromePrefsFormFactorTest {

    private fun clearPrefs() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("browsesth_browser_chrome", 0)
            .edit()
            .clear()
            .commit()
    }

    @Test
    @Config(qualifiers = "sw800dp")
    fun tabletDefaultsRestoreOnAndPromptOff() {
        clearPrefs()
        val prefs = BrowserChromePrefs(RuntimeEnvironment.getApplication())
        assertTrue(prefs.restoreSessionOnLaunch)
        // 互斥：恢复开 → 继续浏览提示强制关。
        assertFalse(prefs.continueBrowsingPrompt)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun phoneDefaultsRestoreOffAndPromptOn() {
        clearPrefs()
        val prefs = BrowserChromePrefs(RuntimeEnvironment.getApplication())
        assertFalse(prefs.restoreSessionOnLaunch)
        assertTrue(prefs.continueBrowsingPrompt)
    }

    @Test
    @Config(qualifiers = "sw800dp")
    fun explicitChoiceWinsOnTablet() {
        clearPrefs()
        val prefs = BrowserChromePrefs(RuntimeEnvironment.getApplication())
        prefs.restoreSessionOnLaunch = false
        assertFalse(prefs.restoreSessionOnLaunch)
    }
}
