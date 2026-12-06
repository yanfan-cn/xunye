package io.legado.app.browser.engine

import android.util.Log
import org.chromium.android_webview.AwBrowserContext
import org.chromium.android_webview.AwBrowserContextStore
import org.chromium.android_webview.AwCookieManager

/** SPEC-222: Aloha incognito context / cookie jar. */
object BrowserIncognitoRuntime {
    private const val TAG = "XunyeNtp"

    fun browserContext(@Suppress("UNUSED_PARAMETER") incognito: Boolean): AwBrowserContext {
        // SPEC-294: this Aloha build traps (SIGTRAP in AwContentsJni.init) once a
        // default-profile WebContents and a named-profile WebContents coexist in the
        // same process. Entering incognito after any normal page, or warming the
        // default profile after restoring an incognito tab, killed the app.
        // Use the default profile for both modes until the kernel can host multiple
        // profiles; the trade-off (shared cache/cookies/storage) is approved in
        // SPEC-294. The leftover named context is still deleted on exit.
        return AwBrowserContext.getDefault()
            ?: error("AwBrowserContext.getDefault() is null")
    }

    fun activateCookieJar(incognito: Boolean) {
        try {
            val jar = if (incognito) {
                AwCookieManager.getPrivateCookieManager()
            } else {
                AwCookieManager.getDefaultCookieManager()
            }
            jar.makeActive()
        } catch (t: Throwable) {
            Log.w(TAG, "activateCookieJar failed: ${t.message}")
        }
    }

    fun clearIncognitoData() {
        try {
            AwCookieManager.getPrivateCookieManager().removeAllCookies()
        } catch (t: Throwable) {
            Log.w(TAG, "clear private cookies: ${t.message}")
        }
        try {
            AwBrowserContextStore.deleteNamedContext(BrowserNtpPrefs.INCOGNITO_CONTEXT)
        } catch (t: Throwable) {
            Log.w(TAG, "deleteNamedContext: ${t.message}")
        }
    }
}
