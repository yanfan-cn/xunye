package io.legado.app.browser.engine

import java.util.Locale

enum class BrowserDownloadKind { FILE, PAGE }

enum class BrowserDownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
}

data class BrowserDownloadItem(
    val id: String,
    val url: String,
    val title: String,
    val fileName: String,
    val absolutePath: String,
    val kind: BrowserDownloadKind,
    val status: BrowserDownloadStatus,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    /** SPEC-284: HLS total is estimated from completed segments. */
    val totalBytesEstimated: Boolean = false,
    val mimeType: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** SPEC-119: live download speed in bytes/sec while RUNNING. */
    val speedBps: Long = 0L,
    /** SPEC-146: request headers kept for pause/resume retries. */
    val requestUserAgent: String? = null,
    val requestCookie: String? = null,
    val requestReferer: String? = null,
    /** SPEC-152: 完整请求头 JSON（offer 捕获的 UA/Referer/令牌头等），重试/续传时原样套用。 */
    val requestHeadersJson: String? = null,
) {
    val progressPercent: Int
        get() = if (totalBytes > 0L) {
            ((bytesDownloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            -1
        }

    val speedLabel: String
        get() {
            if (speedBps <= 0L) return ""
            return when {
                speedBps >= 1_048_576L -> String.format(
                    Locale.US,
                    "%.1f MB/s",
                    speedBps / 1_048_576.0,
                )
                speedBps >= 1_024L -> String.format(
                    Locale.US,
                    "%.0f KB/s",
                    speedBps / 1_024.0,
                )
                else -> "$speedBps B/s"
            }
        }

    /** Empty when there is nothing useful to show yet. */
    val sizeLabel: String
        get() {
            if (bytesDownloaded <= 0L && totalBytes <= 0L) return ""
            val done = formatDownloadBytes(bytesDownloaded)
            if (totalBytes <= 0L) return done
            val total = formatDownloadBytes(totalBytes)
            return "$done / ${if (totalBytesEstimated) "≈" else ""}$total"
        }
}

/** SPEC-284: 1024-based file size, with a GB step. */
fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 0L) return ""
    if (bytes < 1_024L) return "$bytes B"
    val kb = bytes / 1_024.0
    if (kb < 1_024.0) {
        return if (kb >= 100.0) {
            String.format(Locale.US, "%.0f KB", kb)
        } else {
            String.format(Locale.US, "%.1f KB", kb)
        }
    }
    val mb = kb / 1_024.0
    if (mb < 1_024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1_024.0)
}