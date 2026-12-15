@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.parser

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.bytes.extensions.readQuotedString
import com.ghost.serialization.parser.common.constants.GhostJsonWriterConstants
import com.ghost.serialization.parser.common.createSourceBridge
import com.ghost.serialization.parser.streaming.GhostJsonReader
import okio.Buffer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The byte and streaming readers must decode the same text whatever mix of escapes and non-ASCII it
 * has, wherever it falls relative to the streaming window, and whatever was decoded just before.
 */
class GhostStringDecodeChannelsTest {

    @Test
    fun escapedStringsKeepTheirNonAsciiText() {
        assertBothDecode(json = "\"日\\n本\"", expected = "日\n本")
        assertBothDecode(json = "\"\\\"é\\\\😀\"", expected = "\"é\\😀")
        assertBothDecode(json = "\"\\u65e5\\ud83d\\ude00ñ\"", expected = "日😀ñ")
        assertBothDecode(json = "\"\\t\"", expected = "\t")
    }

    @Test
    fun longStringsDecodeBeyondTheScratchLimit() {
        for (length in listOf(255, 256, 257, 2730, 2731, WINDOW - 1, WINDOW, WINDOW + 1, WINDOW * 3)) {
            val text = "é".repeat(n = length)
            assertBothDecode(json = "\"$text\"", expected = text)
            assertBothDecode(json = "\"\\n$text\"", expected = "\n$text")
        }
    }

    @Test
    fun malformedUtf8BecomesTheSameReplacementOnBothReaders() {
        val sequences = listOf(
            byteArrayOf(0x80.toByte()),
            byteArrayOf(0xC3.toByte()),
            byteArrayOf(0xE2.toByte(), 0x82.toByte()),
            byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()),
            byteArrayOf(0xFF.toByte())
        )
        for (sequence in sequences) {
            for (prefix in listOf("a", "\\n")) {
                val content = prefix.encodeToByteArray() + sequence + "é".encodeToByteArray()
                val json = "\"".encodeToByteArray() + content + "\"".encodeToByteArray()
                val unescaped = prefix.replace(oldValue = "\\n", newValue = "\n").encodeToByteArray()
                val expected = (unescaped + sequence + "é".encodeToByteArray()).decodeToString()
                assertEquals(expected = expected, actual = readFlat(json = json))
                assertEquals(expected = expected, actual = readStreaming(json = json))
            }
        }
    }

    @Test
    fun mixedStringsStraddlingTheStreamingWindow() {
        val random = Random(seed = 20261215)
        val texts = List(size = 4_000) { randomText(random = random) }
        val json = texts.joinToString(separator = " ") { "\"${escape(text = it)}\"" }.encodeToByteArray()
        val flat = flatReader(json = json)
        val streaming = streamingReader(json = json)
        for (text in texts) {
            assertEquals(expected = text, actual = flat.readQuotedString())
            assertEquals(expected = text, actual = streaming.readQuotedString())
        }
    }

    private fun assertBothDecode(
        json: String,
        expected: String
    ) {
        val bytes = json.encodeToByteArray()
        assertEquals(expected = expected, actual = readFlat(json = bytes))
        assertEquals(expected = expected, actual = readStreaming(json = bytes))
    }

    private fun escape(text: String): String = text
        .replace(oldValue = "\\", newValue = "\\\\")
        .replace(oldValue = "\"", newValue = "\\\"")
        .replace(oldValue = "\n", newValue = "\\n")

    private fun flatReader(json: ByteArray): GhostJsonFlatReader = GhostJsonFlatReader(rawData = json)

    private fun randomText(random: Random): String = buildString {
        repeat(times = random.nextInt(until = 60)) {
            append(FRAGMENTS[random.nextInt(until = FRAGMENTS.size)])
        }
    }

    private fun readFlat(json: ByteArray): String = flatReader(json = json).readQuotedString()

    private fun readStreaming(json: ByteArray): String = streamingReader(json = json).readQuotedString()

    private fun streamingReader(
        json: ByteArray
    ): GhostJsonReader = GhostJsonReader(
        source = createSourceBridge(source = Buffer().write(json))
    )

    private companion object {
        const val WINDOW = GhostJsonWriterConstants.STREAMING_BUFFER_SIZE
        val FRAGMENTS = listOf("a", "b", "xyz", " ", "ñ", "日", "😀", "\n", "\"", "\\")
    }
}
