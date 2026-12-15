package com.ghost.serialization.parser.common

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.bytes.ByteArrayGhostSource
import java.nio.charset.StandardCharsets

private const val INITIAL_DECODE_SCRATCH_CHARS = 256
private const val MAX_DECODE_SCRATCH_CHARS = 8192

/** Shared start value, so a source that only sees ASCII never allocates a scratch. */
private val NO_DECODE_SCRATCH = CharArray(0)

/**
 * Overrides [decodeJsonStringRange] to use [StandardCharsets.ISO_8859_1] for known 7-bit
 * content: a direct byte copy with no ASCII validation, safe since isKnown7BitContent
 * already guarantees all bytes are < 128. Non-ASCII ranges up to [MAX_DECODE_SCRATCH_CHARS]
 * go through [ghostDecodeWellFormedUtf8] with a scratch allocated on first use and
 * reused for the source's lifetime.
 */
@InternalGhostApi
class JvmByteArraySource(
    data: ByteArray
) : ByteArrayGhostSource(data = data) {

    private var decodeScratch = NO_DECODE_SCRATCH

    override fun decodeJsonStringRange(
        start: Int,
        end: Int,
        isKnown7BitContent: Boolean
    ): String {
        if (!isKnown7BitContent) {
            return decodeNonAsciiRange(
                start = start,
                end = end
            )
        }
        return String(
            data,
            start,
            end - start,
            StandardCharsets.ISO_8859_1
        )
    }

    private fun decodeNonAsciiRange(
        start: Int,
        end: Int
    ): String {
        val length = end - start
        if (length > MAX_DECODE_SCRATCH_CHARS) {
            return decodeToString(start = start, end = end)
        }
        return ghostDecodeWellFormedUtf8(
            bytes = data,
            start = start,
            end = end,
            scratch = decodeScratchFor(length = length)
        ) ?: decodeToString(start = start, end = end)
    }

    private fun decodeScratchFor(length: Int): CharArray {
        val current = decodeScratch
        if (current.size >= length) return current
        val grownSize = maxOf(length, current.size * 2, INITIAL_DECODE_SCRATCH_CHARS)
            .coerceAtMost(MAX_DECODE_SCRATCH_CHARS)
        return CharArray(grownSize).also { decodeScratch = it }
    }
}

@InternalGhostApi
actual fun createByteArraySource(
    data: ByteArray
): GhostSource = JvmByteArraySource(data = data)
