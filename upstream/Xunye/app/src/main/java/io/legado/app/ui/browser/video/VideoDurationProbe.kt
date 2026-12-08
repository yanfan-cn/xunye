package io.legado.app.ui.browser.video

import java.util.concurrent.ConcurrentHashMap

/**
 * SPEC-319: 探测网页视频时长（播放列表展示 + 默认选最长）。
 *
 * MediaMetadataRetriever 的探测是阻塞的网络/解码操作，调用方必须在 IO 线程执行。
 * 结果缓存，避免同一 URL 反复探测。
 */
object VideoDurationProbe {

    private val cache = ConcurrentHashMap<String, Long>()

    fun cached(url: String): Long? = cache[url]

    /** SPEC-321: 页面 JS 读到的 video.duration 直接写入缓存。 */
    fun put(url: String, ms: Long) {
        if (url.isNotBlank() && ms > 0L) cache[url] = ms
    }

    suspend fun probe(url: String, headers: Map<String, String>): Long? {
        cache[url]?.let { return it }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val ms = runCatching {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(url, headers)
                    retriever.extractMetadata(
                        android.media.MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull()
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
            if (ms != null && ms > 0L) cache[url] = ms
            ms?.takeIf { it > 0L }
        }
    }

    /** mm:ss / h:mm:ss；无效值返回 null，调用方不显示。 */
    fun format(ms: Long?): String? {
        if (ms == null || ms <= 0L) return null
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) {
            "%d:%02d:%02d".format(h, m, s)
        } else {
            "%02d:%02d".format(m, s)
        }
    }
}
