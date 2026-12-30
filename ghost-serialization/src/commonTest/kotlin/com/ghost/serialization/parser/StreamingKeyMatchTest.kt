@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.parser

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.common.constants.GhostJsonWriterConstants
import com.ghost.serialization.parser.common.json.JsonReaderOptions
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.streaming.StreamingGhostSource
import com.ghost.serialization.parser.streaming.beginObject
import com.ghost.serialization.parser.streaming.endObject
import com.ghost.serialization.parser.streaming.nextInt
import com.ghost.serialization.parser.streaming.nextString
import com.ghost.serialization.parser.streaming.selectNameAndConsume
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.ghost.serialization.parser.common.constants.GhostJsonScanConstants as SCN

/**
 * The streaming reader compares the predicted key eight bytes at a time inside its buffered window
 * and byte by byte across its end, so every key length is checked on both sides of that end, with
 * the key itself and with keys that differ in a single byte.
 */
class StreamingKeyMatchTest {

    @Test
    fun differenceInAnyByteIsNotAMatch() {
        for (length in 1..MAX_KEY_LENGTH) {
            val key = keyOf(length = length)
            for (changed in 0 until length) {
                val other = key.replaceRange(startIndex = changed, endIndex = changed + 1, replacement = "Z")
                assertFalse(
                    actual = sourceOf(text = "$other\"").isQuotedKeyAt(start = 0, key = key.encodeToByteArray()),
                    message = "length $length, changed $changed"
                )
            }
        }
    }

    @Test
    fun keyIsMatchedAtEveryOffsetAroundTheWindowEnd() {
        for (length in 1..MAX_KEY_LENGTH) {
            val key = keyOf(length = length)
            for (start in WINDOW - length - 2..WINDOW + 1) {
                val source = sourceOf(text = " ".repeat(start) + key + "\"")
                source[0]
                assertTrue(
                    actual = source.isQuotedKeyAt(start = start, key = key.encodeToByteArray()),
                    message = "length $length, start $start"
                )
            }
        }
    }

    @Test
    fun longerShorterOrTruncatedKeyIsNotAMatch() {
        val key = "identifier".encodeToByteArray()
        for (text in listOf("identifiers\"", "identifie\"", "identifier", "ident", "", "identifier\\\"")) {
            assertFalse(
                actual = sourceOf(text = text).isQuotedKeyAt(start = 0, key = key),
                message = text
            )
        }
    }

    @Test
    fun readerSelectsKeysAcrossTheWindowEnd() {
        val names = arrayOf("pad", "id", "identifier", "profile_background_image")
        val options = JsonReaderOptions.of(*names)
        for (padLength in WINDOW - 90..WINDOW + 10) {
            val pad = "x".repeat(padLength)
            val json = """{"pad":"$pad","id":1,"identifies":2,"identifier":3,"profile_background_image":4}"""
            val reader = GhostJsonReader(okioSource = Buffer().writeUtf8(string = json))
            reader.beginObject()
            assertEquals(expected = 0, actual = reader.selectNameAndConsume(options = options))
            assertEquals(expected = pad, actual = reader.nextString())
            val selected = List(size = 4) {
                reader.selectNameAndConsume(options = options) to reader.nextInt()
            }
            assertEquals(
                expected = listOf(1 to 1, SCN.MATCH_NONE to 2, 2 to 3, 3 to 4),
                actual = selected,
                message = "pad $padLength"
            )
            reader.endObject()
        }
    }

    private fun keyOf(length: Int): String = CharArray(size = length) { 'a' + it % 26 }.concatToString()

    private fun sourceOf(text: String): StreamingGhostSource =
        StreamingGhostSource(okioSource = Buffer().writeUtf8(string = text))

    private companion object {
        const val MAX_KEY_LENGTH = 20
        const val WINDOW = GhostJsonWriterConstants.STREAMING_BUFFER_SIZE
    }
}
