package io.legado.app.browser.engine

import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.util.Log
import io.legado.app.BuildConfig
import java.io.File

/**
 * SPEC-267: persist per-tab AwContents/WebView navigation [Bundle] across process death
 * so restore-on-launch can keep back/forward history.
 *
 * SPEC-278: the file is now a self-describing envelope ([BrowserNavStateCodec]) with a
 * size cap, it is written atomically (tmp + rename) and any snapshot that fails
 * validation is deleted instead of being replayed on every cold start.
 */
object BrowserTabWebStateStore {
    private const val TAG = "BrowserTabWebState"
    private const val DIR = "browser_tab_web_state"

    @Volatile
    private var root: File? = null

    fun init(context: Context) {
        val dir = File(context.applicationContext.filesDir, DIR)
        if (!dir.isDirectory) dir.mkdirs()
        root = dir
    }

    fun save(context: Context, tabId: String, state: Bundle) {
        if (tabId.isBlank()) return
        val dir = root ?: File(context.applicationContext.filesDir, DIR).also {
            it.mkdirs()
            root = it
        }
        val file = File(dir, fileName(tabId))
        val plain = runCatching {
            val parcel = Parcel.obtain()
            try {
                state.writeToParcel(parcel, 0)
                parcel.marshall()
            } finally {
                parcel.recycle()
            }
        }.onFailure {
            Log.w(TAG, "save $tabId: ${it.message}")
        }.getOrNull() ?: return
        if (plain.size > BrowserInputLimits.MAX_NAV_STATE_BYTES) {
            // SPEC-278: oversized snapshots are dropped, not truncated (a truncated
            // Bundle is exactly what makes restoreState abort).
            Log.w(TAG, "save $tabId: snapshot too large (${plain.size}B), dropped")
            runCatching { file.delete() }
            return
        }
        val payload = BrowserNavStateCodec.encode(
            body = plain,
            engine = engineTag(context),
            savedAt = System.currentTimeMillis(),
        )
        if (payload == null) {
            Log.w(TAG, "save $tabId: encode failed")
            runCatching { file.delete() }
            return
        }
        writeAtomically(file, payload)
    }

    fun load(context: Context, tabId: String): Bundle? {
        if (tabId.isBlank()) return null
        val dir = root ?: File(context.applicationContext.filesDir, DIR)
        val file = File(dir, fileName(tabId))
        if (!file.isFile || file.length() == 0L) return null
        val raw = runCatching { file.readBytes() }.getOrNull()
        return when (val decoded = BrowserNavStateCodec.decode(raw, engineTag(context))) {
            is BrowserNavStateCodec.DecodeResult.Ok -> {
                val bytes = decoded.body
                val restored = runCatching {
                    val parcel = Parcel.obtain()
                    try {
                        parcel.unmarshall(bytes, 0, bytes.size)
                        parcel.setDataPosition(0)
                        Bundle.CREATOR.createFromParcel(parcel)
                    } finally {
                        parcel.recycle()
                    }
                }.onFailure {
                    Log.w(TAG, "load $tabId: ${it.message}")
                }.getOrNull()
                if (restored == null) {
                    // SPEC-278: unusable snapshot must not be retried next launch.
                    runCatching { file.delete() }
                }
                restored
            }
            is BrowserNavStateCodec.DecodeResult.Rejected -> {
                Log.w(TAG, "load $tabId: rejected ${decoded.reason}")
                runCatching { file.delete() }
                null
            }
        }
    }

    fun remove(context: Context, tabId: String) {
        if (tabId.isBlank()) return
        val dir = root ?: File(context.applicationContext.filesDir, DIR)
        runCatching { File(dir, fileName(tabId)).delete() }
    }

    fun clear(context: Context) {
        val dir = root ?: File(context.applicationContext.filesDir, DIR)
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    /**
     * SPEC-278: kernel identity of the current process. A snapshot written by another
     * kernel/app build is not handed to `restoreState`.
     */
    internal fun engineTag(context: Context): String {
        val webView = runCatching {
            android.webkit.WebView.getCurrentWebViewPackage()?.let {
                "${it.packageName}@${it.versionName}"
            }
        }.getOrNull() ?: "wv-unknown"
        return "${BuildConfig.FLAVOR}/${BuildConfig.VERSION_NAME}/$webView"
    }

    /** SPEC-278: tmp + fsync + rename so a kill mid-write cannot truncate the previous file. */
    private fun writeAtomically(file: File, payload: ByteArray) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        runCatching {
            java.io.FileOutputStream(tmp).use { out ->
                out.write(payload)
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(file)) {
                // renameTo may fail on some filesystems when the target exists.
                file.delete()
                if (!tmp.renameTo(file)) throw java.io.IOException("rename failed")
            }
        }.onFailure {
            Log.w(TAG, "save ${file.name}: ${it.message}")
            // SPEC-278: keep the previous (valid) snapshot — that is the whole point of
            // replacing atomically. Only the half-written tmp file is discarded.
            runCatching { tmp.delete() }
        }
    }

    private fun fileName(tabId: String): String =
        tabId.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".bin"
}
