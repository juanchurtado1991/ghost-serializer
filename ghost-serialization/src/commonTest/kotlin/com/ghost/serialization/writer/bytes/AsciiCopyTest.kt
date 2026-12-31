@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.writer.bytes

import com.ghost.serialization.InternalGhostApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * Checks the per-platform [copyAsciiToByteArray] against one reference: only the requested chars
 * are written, at the requested offset, whatever the length and wherever the text came from.
 */
class AsciiCopyTest {

    @Test
    fun copiesEveryAsciiChar() {
        val text = CharArray(size = ASCII_CHARS) { it.toChar() }.concatToString()
        val dest = ByteArray(size = ASCII_CHARS)
        text.copyAsciiToByteArray(dest = dest, destOffset = 0, length = ASCII_CHARS)
        assertContentEquals(
            expected = ByteArray(size = ASCII_CHARS) { it.toByte() },
            actual = dest
        )
    }

    @Test
    fun writesOnlyTheRequestedRange() {
        // The second text is cut out of one that is not ASCII, which a platform may store differently.
        val cutFromWiderText = "日${plainText(length = MAX_LENGTH)}日".substring(startIndex = 1, endIndex = MAX_LENGTH + 1)
        for (text in listOf(plainText(length = MAX_LENGTH), cutFromWiderText)) {
            for (length in 0..MAX_LENGTH) {
                for (offset in 0..3) {
                    val dest = ByteArray(size = MAX_LENGTH + 8) { UNTOUCHED }
                    text.copyAsciiToByteArray(dest = dest, destOffset = offset, length = length)
                    val expected = ByteArray(size = dest.size) { index ->
                        if (index in offset..<offset + length) text[index - offset].code.toByte() else UNTOUCHED
                    }
                    assertContentEquals(
                        expected = expected,
                        actual = dest,
                        message = "length $length, offset $offset"
                    )
                }
            }
        }
    }

    @Test
    fun writerQuotesPlainTextOfEveryLength() {
        for (length in 0..600) {
            val text = plainText(length = length)
            val flat = FlatByteArrayWriter(initialCapacity = 2)
            GhostJsonWriter(flatBuffer = flat).writeStringValueRaw(value = text)
            assertEquals(
                expected = "\"$text\"",
                actual = flat.toByteArray().decodeToString()
            )
        }
    }

    private fun plainText(length: Int): String = CharArray(size = length) { 'a' + it % 26 }.concatToString()

    private companion object {
        const val ASCII_CHARS = 128
        const val MAX_LENGTH = 40
        const val UNTOUCHED: Byte = -1
    }
}
