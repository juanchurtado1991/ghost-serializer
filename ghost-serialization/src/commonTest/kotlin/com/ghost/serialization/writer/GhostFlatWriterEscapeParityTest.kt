@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.writer.bytes

import com.ghost.serialization.InternalGhostApi
import okio.Buffer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The flat writer escapes strings in its own single pass, so it is checked byte for byte against
 * the Okio-sink channel, which keeps the generic escape path.
 */
class GhostFlatWriterEscapeParityTest {

    @Test
    fun matchesSinkChannelAcrossChunkBoundaries() {
        val fragments = listOf("\"", "\u0001", "\n", "é", "日", "😀", "\uD83D", "\uDE00")
        val prefixLengths = listOf(0, 1, 254, 255, 256, 257, 510, 511, 512, 513, 1024)
        for (prefixLength in prefixLengths) {
            for (fragment in fragments) {
                assertSameOutput(text = "a".repeat(prefixLength) + fragment)
                assertSameOutput(text = "日".repeat(prefixLength) + fragment + "z")
            }
        }
    }

    @Test
    fun matchesSinkChannelOnRandomStrings() {
        val random = Random(seed = 20261215)
        repeat(times = 5_000) {
            val length = random.nextInt(until = 700)
            val text = CharArray(size = length) { randomChar(random = random) }.concatToString()
            assertSameOutput(text = text)
        }
    }

    @Test
    fun reusedWriterKeepsNothingFromTheChunksOfEarlierStrings() {
        val longText = "日\"".repeat(400)
        val shortText = "é\n"
        val flat = FlatByteArrayWriter(initialCapacity = 2)
        val writer = GhostJsonWriter(flatBuffer = flat)
        writer.writeStringValueRaw(value = longText)
        writer.writeStringValueRaw(value = shortText)
        assertEquals(
            expected = "\"" + "日\\\"".repeat(400) + "\"\"é\\n\"",
            actual = flat.toByteArray().decodeToString()
        )
    }

    private fun assertSameOutput(text: String) {
        val sink = Buffer()
        GhostJsonWriter(sink = sink).apply {
            writeStringValueRaw(value = text)
            flush()
        }
        val flat = FlatByteArrayWriter(initialCapacity = 2)
        GhostJsonWriter(flatBuffer = flat).writeStringValueRaw(value = text)
        assertEquals(
            expected = sink.readByteString().hex(),
            actual = flat.toByteArray().toHexString()
        )
    }

    private fun randomChar(random: Random): Char = when (random.nextInt(until = 6)) {
        0, 1 -> random.nextInt(from = 0x20, until = 0x7F)
        2 -> random.nextInt(until = 0x20)
        3 -> random.nextInt(until = 0x800)
        4 -> random.nextInt(until = 0x10000)
        else -> random.nextInt(from = 0xD800, until = 0xE000)
    }.toChar()
}
