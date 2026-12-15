@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.bytes.extensions.decodeResilient
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.parser.strings.beginArray
import com.ghost.serialization.parser.strings.consumeArraySeparator
import com.ghost.serialization.parser.strings.endArray
import com.ghost.serialization.parser.strings.nextInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * A resilient block discards its exceptions, so their JSONPath is built only if something reads it. Building it
 * for every invalid element re-scanned the document each time, which made long lists quadratic.
 */
class GhostResilientErrorTest {

    @Test
    fun bytesErrorInsideABlockHasItsPath() {
        val reader = GhostJsonFlatReader(rawData = INVALID_ELEMENT.encodeToByteArray())
        var path: String? = null
        reader.beginArray()
        val decoded = reader.decodeResilient {
            path = assertFailsWith<GhostJsonException> { reader.nextInt() }.path
            reader.nextInt()
        }
        assertNull(actual = decoded)
        assertEquals(expected = "$[0]", actual = path)
    }

    @Test
    fun bytesErrorOutsideABlockKeepsItsPathWhenTheBufferIsReused() {
        val buffer = INVALID_ELEMENT.encodeToByteArray()
        val reader = GhostJsonFlatReader(rawData = buffer)
        reader.beginArray()
        assertNull(actual = reader.decodeResilient { reader.nextInt() })
        reader.reset(newData = buffer)
        reader.beginArray()
        val error = assertFailsWith<GhostJsonException> { reader.nextInt() }
        buffer.fill(element = 0)
        assertEquals(expected = "$[0]", actual = error.path)
    }

    @Test
    fun manyInvalidElementsDecodeInLinearTime() {
        val count = 20_000
        val json = (1..count).joinToString(separator = ",", prefix = "[", postfix = "]") { "{\"name\":\"item $it\"}" }
        val bytes = json.encodeToByteArray()
        assertBelowLimit(elapsed = measureTime { skipAllFromBytes(bytes = bytes, count = count) })
        assertBelowLimit(elapsed = measureTime { skipAllFromString(json = json, count = count) })
    }

    @Test
    fun stringErrorKeepsItsPathWhenTheReaderIsReused() {
        val reader = GhostJsonStringReader(rawData = INVALID_ELEMENT)
        reader.beginArray()
        val error = assertFailsWith<GhostJsonException> { reader.nextInt() }
        reader.reset(newData = "{}")
        assertEquals(expected = "$[0]", actual = error.path)
    }

    private fun assertBelowLimit(
        elapsed: Duration
    ) {
        assertTrue(actual = elapsed < TIME_LIMIT, message = "Took $elapsed")
    }

    private fun skipAllFromBytes(
        bytes: ByteArray,
        count: Int
    ) {
        val reader = GhostJsonFlatReader(rawData = bytes)
        reader.beginArray()
        repeat(times = count) {
            reader.consumeArraySeparator()
            assertNull(actual = reader.decodeResilient { reader.nextInt() })
        }
        reader.endArray()
    }

    private fun skipAllFromString(
        json: String,
        count: Int
    ) {
        val reader = GhostJsonStringReader(rawData = json)
        reader.beginArray()
        repeat(times = count) {
            reader.consumeArraySeparator()
            assertNull(actual = reader.decodeResilient { reader.nextInt() })
        }
        reader.endArray()
    }

    private companion object {
        const val INVALID_ELEMENT = """["x"]"""
        val TIME_LIMIT = 3.seconds
    }
}
