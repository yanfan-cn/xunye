package io.legado.app.browser.engine

import android.content.Context
import androidx.annotation.StringRes
import io.legado.app.R
import io.legado.app.help.http.HttpCacheType
import io.legado.app.help.http.clearHttpCache
import java.io.File
import splitties.init.appCtx

/**
 * SPEC-230: 统一的存储与缓存口径。
 *
 * 分类覆盖应用内所有可安全清理的缓存目录；清理不动用户数据
 * （下载内容、书籍缓存目录、书签/历史/密码、Cookie 与站点数据）。
 * 目录清单基于 2026-11-04 真机实测（见 LOG-230）。
 */
enum class StorageCacheCategory(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
) {
    COVER(R.string.x_engine_cache_cover_title, R.string.x_engine_cache_cover_desc),
    MANGA(R.string.x_engine_cache_manga_title, R.string.x_engine_cache_manga_desc),
    MEDIA(R.string.x_engine_cache_media_title, R.string.x_engine_cache_media_desc),
    KERNEL_HTTP(
        R.string.x_engine_cache_kernel_http_title,
        R.string.x_engine_cache_kernel_http_desc,
    ),
    KERNEL_DIAG(
        R.string.x_engine_cache_kernel_diag_title,
        R.string.x_engine_cache_kernel_diag_desc,
    ),
    OTHER(R.string.x_engine_cache_other_title, R.string.x_engine_cache_other_desc),
    ;

    val title: String get() = appCtx.getString(titleRes)
    val description: String get() = appCtx.getString(descriptionRes)

    fun dirs(context: Context): List<File> = when (this) {
        COVER -> listOf(
            File(context.cacheDir, HttpCacheType.COVER.dirName),
            File(context.filesDir, "cover_cache"),
        )
        MANGA -> listOf(
            File(context.cacheDir, HttpCacheType.MANGA.dirName),
            File(context.cacheDir, "manga_previews"),
        )
        MEDIA -> listOfNotNull(context.externalCacheDir?.let { File(it, "exoplayer") })
        KERNEL_HTTP -> listOf(
            File(context.cacheDir, "WebView/Default/HTTP Cache"),
            File(File(context.applicationInfo.dataDir, "app_br_webview"), "Default/HTTP Cache"),
        )
        KERNEL_DIAG -> listOf(
            File(File(context.applicationInfo.dataDir, "app_br_webview"), "BrowserMetrics"),
            File(context.cacheDir, "WebView/Crashpad"),
            File(context.cacheDir, "Crash Reports"),
        )
        OTHER -> otherCacheDirs(context)
    }

    fun sizeBytes(context: Context): Long = dirs(context).sumOf { dirSize(it) }

    /** 逐项清理；返回实际删除的字节数（按清理前大小计）。 */
    fun clear(context: Context): Long {
        val before = sizeBytes(context)
        when (this) {
            COVER -> runCatching { clearHttpCache(HttpCacheType.COVER) }
            MANGA -> runCatching { clearHttpCache(HttpCacheType.MANGA) }
            else -> Unit
        }
        dirs(context).forEach { root ->
            runCatching {
                if (root.exists()) root.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
        return before
    }

    companion object {
        /** 一键清理：全部分类。 */
        fun clearAll(context: Context): Map<StorageCacheCategory, Long> =
            entries.associateWith { it.clear(context) }

        fun totalBytes(context: Context): Long =
            entries.sumOf { it.sizeBytes(context) }

        private fun claimedNames(): Set<String> = setOf(
            HttpCacheType.COVER.dirName,
            HttpCacheType.MANGA.dirName,
            "manga_previews",
            "WebView",
            "Crash Reports",
        )

        /** OTHER = cache 目录中未被其它分类认领的子目录 + 外部缓存未被认领的子目录。 */
        private fun otherCacheDirs(context: Context): List<File> {
            val internal = context.cacheDir
                .listFiles()
                .orEmpty()
                .filter { it.name !in claimedNames() }
            val externalRoot = context.externalCacheDir
            val external = externalRoot
                ?.listFiles()
                .orEmpty()
                .filter { it.name != "exoplayer" }
            return internal + external
        }

        fun dirSize(file: File): Long {
            if (!file.exists()) return 0L
            if (file.isFile) return file.length()
            return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
    }
}

fun formatStorageSize(bytes: Long): String = formatStorageSize(bytes, null)

fun formatStorageSize(bytes: Long, context: Context?): String = when {
    bytes <= 0L -> "0 MB"
    bytes < 1024L * 1024L ->
        context?.getString(R.string.x_engine_size_less_than_1mb) ?: "< 1 MB"
    bytes < 1024L * 1024L * 1024L -> "${bytes / (1024L * 1024L)} MB"
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
