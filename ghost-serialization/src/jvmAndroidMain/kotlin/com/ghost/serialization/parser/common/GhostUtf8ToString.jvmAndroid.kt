@file:Suppress("NOTHING_TO_INLINE")

package com.ghost.serialization.parser.common

import com.ghost.serialization.parser.common.constants.GhostJsonTokens as TOK
import com.ghost.serialization.parser.common.constants.GhostJsonWriterConstants as WR

/** Negative on purpose: OR-ing it, shifted or not, into a code point keeps the result negative. */
private const val INVALID_SEQUENCE = -1

/**
 * Decodes well-formed UTF-8 `bytes[start, end)` into [scratch] and builds the String from it, or
 * returns null on the first malformed sequence so the caller keeps the JDK's replacement semantics.
 * The JDK's `String(bytes, UTF_8)` allocates a Latin-1 trial copy, a worst-case UTF-16 buffer of
 * twice the byte length and a trimmed copy for every non-ASCII string; this allocates only what
 * `String(char[])` needs. [scratch] must hold at least `end - start` chars.
 */
internal fun ghostDecodeWellFormedUtf8(
    bytes: ByteArray,
    start: Int,
    end: Int,
    scratch: CharArray
): String? {
    var readIndex = start
    var charCount = 0
    while (readIndex < end) {
        val lead = bytes[readIndex].toInt() and TOK.BYTE_MASK
        if (lead < WR.UTF8_1BYTE_LIMIT) {
            scratch[charCount++] = lead.toChar()
            readIndex++
            continue
        }
        when {
            (lead shr WR.UTF8_2BYTE_LEAD_SHIFT) == WR.UTF8_2BYTE_LEAD_TAG -> {
                val codePoint = decodeTwoBytes(
                    bytes = bytes,
                    index = readIndex,
                    end = end,
                    lead = lead
                )
                if (codePoint < WR.UTF8_1BYTE_LIMIT) return null
                scratch[charCount++] = codePoint.toChar()
                readIndex += WR.UTF8_2BYTE_SIZE
            }

            (lead shr WR.UTF8_3BYTE_LEAD_SHIFT) == WR.UTF8_3BYTE_LEAD_TAG -> {
                val codePoint = decodeThreeBytes(
                    bytes = bytes,
                    index = readIndex,
                    end = end,
                    lead = lead
                )
                val isMalformed = codePoint < WR.UTF8_2BYTE_LIMIT ||
                    codePoint in TOK.HIGH_SURROGATE_START..TOK.LOW_SURROGATE_END
                if (isMalformed) return null
                scratch[charCount++] = codePoint.toChar()
                readIndex += WR.UTF8_3BYTE_SIZE
            }

            else -> {
                val codePoint = decodeFourBytes(
                    bytes = bytes,
                    index = readIndex,
                    end = end,
                    lead = lead
                )
                if (codePoint !in TOK.UNICODE_BASE..TOK.UNICODE_MAX_CODE_POINT) return null
                val offset = codePoint - TOK.UNICODE_BASE
                scratch[charCount++] = (TOK.HIGH_SURROGATE_START + (offset shr TOK.SHIFT_10)).toChar()
                scratch[charCount++] = (TOK.LOW_SURROGATE_START + (offset and WR.SURROGATE_PAIR_MASK)).toChar()
                readIndex += WR.UTF8_4BYTE_SIZE
            }
        }
    }
    return String(scratch, 0, charCount)
}

private inline fun decodeTwoBytes(
    bytes: ByteArray,
    index: Int,
    end: Int,
    lead: Int
): Int = ((lead and WR.UTF8_2BYTE_PAYLOAD_MASK) shl WR.UTF8_SHIFT_6) or
    continuationPayload(bytes = bytes, index = index + 1, end = end)

private inline fun decodeThreeBytes(
    bytes: ByteArray,
    index: Int,
    end: Int,
    lead: Int
): Int = ((lead and WR.UTF8_3BYTE_PAYLOAD_MASK) shl WR.UTF8_SHIFT_12) or
    (continuationPayload(bytes = bytes, index = index + 1, end = end) shl WR.UTF8_SHIFT_6) or
    continuationPayload(bytes = bytes, index = index + 2, end = end)

/** Also rejects a [lead] that starts no sequence: a stray continuation byte or `0xF8..0xFF`. */
private inline fun decodeFourBytes(
    bytes: ByteArray,
    index: Int,
    end: Int,
    lead: Int
): Int {
    val isFourByteLead = (lead and WR.UTF8_4BYTE_PAYLOAD_MASK.inv()) == WR.UTF8_4BYTE_PREFIX
    if (!isFourByteLead) return INVALID_SEQUENCE
    return ((lead and WR.UTF8_4BYTE_PAYLOAD_MASK) shl WR.UTF8_SHIFT_18) or
        (continuationPayload(bytes = bytes, index = index + 1, end = end) shl WR.UTF8_SHIFT_12) or
        (continuationPayload(bytes = bytes, index = index + 2, end = end) shl WR.UTF8_SHIFT_6) or
        continuationPayload(bytes = bytes, index = index + 3, end = end)
}

private inline fun continuationPayload(
    bytes: ByteArray,
    index: Int,
    end: Int
): Int {
    if (index >= end) return INVALID_SEQUENCE
    val byteValue = bytes[index].toInt() and TOK.BYTE_MASK
    val isContinuation = (byteValue and WR.UTF8_CONT_MASK.inv()) == WR.UTF8_CONT_PREFIX
    return if (isContinuation) byteValue and WR.UTF8_CONT_MASK else INVALID_SEQUENCE
}
