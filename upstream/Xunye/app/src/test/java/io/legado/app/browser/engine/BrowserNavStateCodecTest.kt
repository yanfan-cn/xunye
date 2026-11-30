package io.legado.app.browser.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-278: envelope validation. Everything rejected here is what would otherwise be
 * replayed into `restoreState` on every cold start (the "app can no longer be opened" loop).
 */
class BrowserNavStateCodecTest {

    private val body = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
    private val engine = "com.android.chrome@141.0"

    private fun encoded(
        bytes: ByteArray = body,
        tag: String = engine,
        savedAt: Long = 1_700_000_000_000L,
    ): ByteArray = BrowserNavStateCodec.encode(bytes, tag, savedAt)!!

    @Test
    fun roundTripKeepsBody() {
        val decoded = BrowserNavStateCodec.decode(encoded(), engine)
        assertTrue(decoded is BrowserNavStateCodec.DecodeResult.Ok)
        decoded as BrowserNavStateCodec.DecodeResult.Ok
        assertArrayEquals(body, decoded.body)
        assertEquals(1_700_000_000_000L, decoded.savedAt)
    }

    @Test
    fun emptyOrOversizedBodyIsNotWritten() {
        assertNull(BrowserNavStateCodec.encode(ByteArray(0), engine, 0L))
        val tooLarge = ByteArray(BrowserInputLimits.MAX_NAV_STATE_BYTES + 1)
        assertNull(BrowserNavStateCodec.encode(tooLarge, engine, 0L))
    }

    @Test
    fun emptyAndGarbageFilesAreRejected() {
        assertEquals(
            BrowserNavStateCodec.Reject.EMPTY,
            rejectOf(ByteArray(0)),
        )
        assertEquals(
            BrowserNavStateCodec.Reject.BAD_MAGIC,
            rejectOf(ByteArray(32) { 7 }),
        )
    }

    /** 1.0.7 and older wrote raw `Bundle.marshall()` bytes — never hand those over. */
    @Test
    fun legacyRawParcelIsRejected() {
        // A real parcel body is longer than the header, so it fails on the magic.
        assertEquals(
            BrowserNavStateCodec.Reject.BAD_MAGIC,
            rejectOf(ByteArray(64) { it.toByte() }),
        )
        // A very short leftover is caught earlier as a truncated file.
        assertEquals(BrowserNavStateCodec.Reject.TRUNCATED, rejectOf(body))
    }

    /** An OTA of the kernel invalidates every snapshot: it is dropped, not restored. */
    @Test
    fun differentKernelIsRejected() {
        assertEquals(
            BrowserNavStateCodec.Reject.ENGINE_MISMATCH,
            rejectOf(encoded(tag = "com.android.chrome@140.0")),
        )
    }

    @Test
    fun truncatedPayloadIsRejected() {
        val full = encoded()
        assertEquals(
            BrowserNavStateCodec.Reject.TRUNCATED,
            rejectOf(full.copyOf(full.size - 3)),
        )
    }

    @Test
    fun corruptedByteIsRejected() {
        val full = encoded()
        full[full.size - 1] = (full[full.size - 1] + 1).toByte()
        assertEquals(BrowserNavStateCodec.Reject.CORRUPT, rejectOf(full))
    }

    @Test
    fun oversizedFileIsRejectedBeforeDecoding() {
        val huge = ByteArray(BrowserInputLimits.MAX_NAV_STATE_BYTES + 4096)
        assertEquals(BrowserNavStateCodec.Reject.TOO_LARGE, rejectOf(huge))
    }

    private fun rejectOf(bytes: ByteArray): BrowserNavStateCodec.Reject? {
        val decoded = BrowserNavStateCodec.decode(bytes, engine)
        assertTrue(
            "expected rejection but got $decoded",
            decoded is BrowserNavStateCodec.DecodeResult.Rejected,
        )
        return (decoded as BrowserNavStateCodec.DecodeResult.Rejected).reason
    }
}
