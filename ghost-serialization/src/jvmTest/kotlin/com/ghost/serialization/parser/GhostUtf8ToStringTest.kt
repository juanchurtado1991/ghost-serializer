@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.parser

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.common.createByteArraySource
import com.ghost.serialization.parser.common.ghostDecodeWellFormedUtf8
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The JVM's `String(bytes, UTF_8)` is the reference: same text, and the same U+FFFD on bad input. */
class GhostUtf8ToStringTest {

    @Test
    fun decodesEveryCodePoint() {
        for (codePoint in 0..0x10FFFF) {
            if (codePoint in 0xD800..0xDFFF) continue
            val expected = String(Character.toChars(codePoint))
            val bytes = expected.toByteArray()
            assertEquals(
                expected = expected,
                actual = ghostDecodeWellFormedUtf8(
                    bytes = bytes,
                    start = 0,
                    end = bytes.size,
                    scratch = CharArray(bytes.size)
                )
            )
        }
    }

    @Test
    fun everyTwoByteInputMatchesTheJdk() {
        for (first in 0..0xFF) {
            for (second in 0..0xFF) {
                assertMatchesJdk(content = byteArrayOf(first.toByte(), second.toByte()))
            }
        }
    }

    @Test
    fun malformedSequencesMatchTheJdk() {
        val malformed = listOf(
            "80", "BF", "C0AF", "C1BF", "C3", "C328", "E0809F", "E09FBF", "E282", "E28228",
            "EDA080", "EDBFBF", "F0808080", "F08FBFBF", "F09F98", "F09F9828", "F4908080",
            "F5808080", "F8888080", "FE", "FF"
        )
        for (hex in malformed) {
            val sequence = hex.chunked(size = 2).map { it.toInt(radix = 16).toByte() }.toByteArray()
            assertNull(
                actual = ghostDecodeWellFormedUtf8(
                    bytes = sequence,
                    start = 0,
                    end = sequence.size,
                    scratch = CharArray(sequence.size)
                ),
                message = hex
            )
            assertMatchesJdk(content = sequence)
            assertMatchesJdk(content = "é".toByteArray() + sequence + "日b".toByteArray())
        }
    }

    @Test
    fun randomBytesMatchTheJdk() {
        val random = Random(seed = 20261215)
        repeat(times = 200_000) {
            val content = ByteArray(random.nextInt(until = 12)) { randomByte(random = random) }
            assertMatchesJdk(content = content)
        }
    }

    @Test
    fun reusesOneSourceAcrossScratchSizes() {
        val lengths = listOf(1, 255, 256, 257, 600, 2730, 2731, 5000, 3)
        val texts = lengths.map { length -> "日".repeat(length) }
        val bytes = texts.joinToString(separator = "").toByteArray()
        val source = createByteArraySource(data = bytes)
        var start = 0
        for (text in texts) {
            val end = start + text.toByteArray().size
            assertEquals(
                expected = text,
                actual = source.decodeJsonStringRange(
                    start = start,
                    end = end,
                    isKnown7BitContent = false
                )
            )
            start = end
        }
    }

    @Test
    fun stopsAtTheRangeEndInsideASequence() {
        val bytes = "日".toByteArray()
        assertNull(
            actual = ghostDecodeWellFormedUtf8(
                bytes = bytes,
                start = 0,
                end = 2,
                scratch = CharArray(2)
            )
        )
        assertNotNull(
            actual = ghostDecodeWellFormedUtf8(
                bytes = bytes,
                start = 0,
                end = 3,
                scratch = CharArray(3)
            )
        )
    }

    /** Decodes [content] from the middle of a larger buffer, as a JSON string value is. */
    private fun assertMatchesJdk(content: ByteArray) {
        val bytes = "\"".toByteArray() + content + "\"".toByteArray()
        assertEquals(
            expected = String(content, Charsets.UTF_8),
            actual = createByteArraySource(data = bytes).decodeJsonStringRange(
                start = 1,
                end = 1 + content.size,
                isKnown7BitContent = false
            )
        )
    }

    private fun randomByte(random: Random): Byte = when (random.nextInt(until = 4)) {
        0 -> random.nextInt(until = 0x80)
        1 -> random.nextInt(from = 0xC0, until = 0x100)
        else -> random.nextInt(from = 0x80, until = 0xC0)
    }.toByte()
}
