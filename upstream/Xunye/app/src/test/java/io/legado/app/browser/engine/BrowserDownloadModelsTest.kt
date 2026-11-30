package io.legado.app.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserDownloadModelsTest {
    @Test
    fun formatsBytesWithBinarySteps() {
        assertEquals("0 B", formatDownloadBytes(0))
        assertEquals("1023 B", formatDownloadBytes(1023))
        assertEquals("1.0 KB", formatDownloadBytes(1024))
        assertEquals("1.5 MB", formatDownloadBytes(1024L * 1024L * 3L / 2L))
        assertEquals("1.00 GB", formatDownloadBytes(1024L * 1024L * 1024L))
        assertEquals("", formatDownloadBytes(-1))
    }

    @Test
    fun sizeLabelShowsEstimateAndUnknownLength() {
        val running = BrowserDownloadItem(
            id = "1",
            url = "https://x",
            title = "x",
            fileName = "x.mp4",
            absolutePath = "/x",
            kind = BrowserDownloadKind.FILE,
            status = BrowserDownloadStatus.RUNNING,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = 4L * 1024L * 1024L,
        )
        assertEquals("1.0 MB / 4.0 MB", running.sizeLabel)
        assertEquals(
            "1.0 MB / ≈4.0 MB",
            running.copy(totalBytesEstimated = true).sizeLabel,
        )
        assertEquals(
            "1.0 MB",
            running.copy(totalBytes = -1L).sizeLabel,
        )
        assertEquals("", running.copy(bytesDownloaded = 0, totalBytes = -1).sizeLabel)
    }

    @Test
    fun speedLabelUsesBinaryUnits() {
        assertEquals(
            "1.0 MB/s",
            BrowserDownloadItem(
                id = "1",
                url = "https://x",
                title = "x",
                fileName = "x",
                absolutePath = "/x",
                kind = BrowserDownloadKind.FILE,
                status = BrowserDownloadStatus.RUNNING,
                speedBps = 1024L * 1024L,
            ).speedLabel,
        )
    }
}
