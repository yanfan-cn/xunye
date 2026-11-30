package io.legado.app.browser.engine

import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * SPEC-278: self-describing envelope for the persisted per-tab navigation Bundle.
 *
 * Layout (big endian):
 * ```
 * magic    : Int    = 0x58595753 ("XYWS")
 * schema   : Byte   = 1
 * engLen   : Byte   utf-8 length of the kernel version string (1..255)
 * engine   : Byte[] kernel/webview version that produced the body
 * savedAt  : Long   System.currentTimeMillis() at save time
 * bodyLen  : Int
 * crc32    : Int    CRC32 over body
 * body     : Byte[] Bundle.marshall()
 * ```
 *
 * Anything that does not match the current schema / kernel / length / CRC is
 * rejected *before* the bytes reach `restoreState`, which is what stops a bad
 * snapshot from being replayed on every cold start (the reported "app can no
 * longer be opened" loop).
 *
 * Pure JVM (no Android types) so the failure matrix is unit-testable.
 */
object BrowserNavStateCodec {

    const val MAGIC: Int = 0x58595753 // "XYWS"
    const val SCHEMA: Int = 1

    /** magic + schema + engineLen + savedAt + bodyLen + crc32 (engine bytes excluded). */
    private const val MIN_HEADER = 4 + 1 + 1 + 8 + 4 + 4

    enum class Reject {
        EMPTY,
        TOO_LARGE,
        BAD_MAGIC,
        BAD_SCHEMA,
        BAD_ENGINE,
        ENGINE_MISMATCH,
        TRUNCATED,
        CORRUPT,
    }

    sealed interface DecodeResult {
        data class Ok(val body: ByteArray, val savedAt: Long) : DecodeResult
        data class Rejected(val reason: Reject) : DecodeResult
    }

    /** Wrap a marshalled Bundle body; null when the body is empty or too large. */
    fun encode(body: ByteArray?, engine: String?, savedAt: Long): ByteArray? {
        if (body == null || body.isEmpty()) return null
        if (body.size > BrowserInputLimits.MAX_NAV_STATE_BYTES) return null
        val engineBytes = (engine?.trim().orEmpty().ifEmpty { "unknown" })
            .toByteArray(Charsets.UTF_8)
        if (engineBytes.size > 255) return null
        val out = ByteBuffer.allocate(MIN_HEADER + engineBytes.size + body.size)
        out.putInt(MAGIC)
        out.put(SCHEMA.toByte())
        out.put(engineBytes.size.toByte())
        out.put(engineBytes)
        out.putLong(savedAt)
        out.putInt(body.size)
        out.putInt(crc(body))
        out.put(body)
        return out.array()
    }

    /** Validate + unwrap; [engine] must equal the kernel that wrote the body. */
    fun decode(raw: ByteArray?, engine: String?): DecodeResult {
        if (raw == null || raw.isEmpty()) return DecodeResult.Rejected(Reject.EMPTY)
        if (raw.size > BrowserInputLimits.MAX_NAV_STATE_BYTES + 1024) {
            return DecodeResult.Rejected(Reject.TOO_LARGE)
        }
        if (raw.size < MIN_HEADER) return DecodeResult.Rejected(Reject.TRUNCATED)
        val buf = ByteBuffer.wrap(raw)
        if (buf.int != MAGIC) return DecodeResult.Rejected(Reject.BAD_MAGIC)
        if (buf.get() != SCHEMA.toByte()) return DecodeResult.Rejected(Reject.BAD_SCHEMA)
        val engineLen = buf.get().toInt() and 0xFF
        if (engineLen <= 0) return DecodeResult.Rejected(Reject.BAD_ENGINE)
        if (buf.remaining() < engineLen + 16) return DecodeResult.Rejected(Reject.TRUNCATED)
        val engineBytes = ByteArray(engineLen).also { buf.get(it) }
        val encodedEngine = runCatching { String(engineBytes, Charsets.UTF_8) }.getOrNull()
            ?: return DecodeResult.Rejected(Reject.BAD_ENGINE)
        val savedAt = buf.long
        val bodyLen = buf.int
        val expectedCrc = buf.int
        if (bodyLen <= 0) return DecodeResult.Rejected(Reject.TRUNCATED)
        if (bodyLen > BrowserInputLimits.MAX_NAV_STATE_BYTES) {
            return DecodeResult.Rejected(Reject.TOO_LARGE)
        }
        if (buf.remaining() != bodyLen) return DecodeResult.Rejected(Reject.TRUNCATED)
        val body = ByteArray(bodyLen).also { buf.get(it) }
        if (crc(body) != expectedCrc) return DecodeResult.Rejected(Reject.CORRUPT)
        val current = (engine?.trim().orEmpty().ifEmpty { "unknown" })
        if (encodedEngine != current) return DecodeResult.Rejected(Reject.ENGINE_MISMATCH)
        return DecodeResult.Ok(body, savedAt)
    }

    /** Best-effort human reason for logs (never includes user content). */
    fun describe(result: DecodeResult): String = when (result) {
        is DecodeResult.Ok -> "ok"
        is DecodeResult.Rejected -> result.reason.name
    }

    private fun crc(bytes: ByteArray): Int {
        val crc = CRC32()
        crc.update(bytes, 0, bytes.size)
        return crc.value.toInt()
    }
}
