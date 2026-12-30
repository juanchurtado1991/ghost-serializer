@file:OptIn(ExperimentalGhostRawJsonApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.common.constants.GhostJsonNumericLimits.MAX_DEPTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class RawJsonParseTest {

    @Test
    fun acceptsEveryKindOfValue() {
        val documents = listOf(
            "{}", "[]", """{"a":[1,{"b":null}]}""", "\"text\"", "\"\"", "true", "false", "null",
            "0", "-0", "1.0", "1e400", "-12.5E-3", "12345678901234567890"
        )
        for (document in documents) {
            val parsed = RawJson.parseUtf8(bytes = document.encodeToByteArray())
            assertEquals(
                expected = document,
                actual = parsed.decodeToString()
            )
        }
    }

    @Test
    fun acceptsNestingUpToTheLimit() {
        val document = nestedArrays(depth = MAX_DEPTH)

        assertEquals(
            expected = document,
            actual = RawJson.parseUtf8(bytes = document.encodeToByteArray()).decodeToString()
        )
    }

    @Test
    fun rejectsInvalidDocuments() {
        val documents = listOf(
            "", " \n\t", "tru", "truex", "01", "1.", "-", "1e", "+1", "NaN", "[1,]", "[,1]", "[1 2]", "[",
            """{"a" 1}""", """{"a":1,}""", """{"a":}""", "{a:1}", "{", "\"open", "\"\\x\"", "\"\\u12G4\"",
            "[] []", "{} x", "[1}", "\"line\nbreak\"", "{\"tab\t\":1}", nestedArrays(depth = MAX_DEPTH + 1)
        )
        for (document in documents) {
            val bytes = document.encodeToByteArray()
            assertFailsWith<GhostJsonException>(message = "Accepted: $document") {
                RawJson.parseUtf8(bytes = bytes)
            }
            assertNull(
                actual = RawJson.parseUtf8OrNull(bytes = bytes),
                message = "Accepted: $document"
            )
        }
    }

    @Test
    fun rejectsRangesOutsideTheArray() {
        val bytes = "[1]".encodeToByteArray()
        val ranges = listOf(-1 to 1, 0 to 4, 4 to 0, 1 to -1, 1 to Int.MAX_VALUE)
        for ((offset, length) in ranges) {
            assertFailsWith<IllegalArgumentException> {
                RawJson.parseUtf8(
                    bytes = bytes,
                    offset = offset,
                    length = length
                )
            }
        }
    }

    @Test
    fun reportsThePositionOfTrailingContent() {
        val failure = assertFailsWith<GhostJsonException> {
            RawJson.parseUtf8(bytes = "[1]\n x".encodeToByteArray())
        }

        assertEquals(
            expected = 1,
            actual = failure.line
        )
        assertEquals(
            expected = 1,
            actual = failure.column
        )
    }

    @Test
    fun returnsASliceWithoutTheSurroundingWhitespace() {
        val bytes = " \r\n\t[1, 2] \n".encodeToByteArray()
        val parsed = RawJson.parseUtf8(bytes = bytes)

        assertSame(
            expected = bytes,
            actual = parsed.storage
        )
        assertEquals(
            expected = 4,
            actual = parsed.storageOffset
        )
        assertEquals(
            expected = "[1, 2]",
            actual = parsed.decodeToString()
        )
    }

    @Test
    fun validatesOnlyTheGivenRange() {
        val bytes = "xx[1]yy".encodeToByteArray()
        val parsed = RawJson.parseUtf8OrNull(
            bytes = bytes,
            offset = 2,
            length = 3
        )

        assertEquals(
            expected = RawJson.fromString(json = "[1]"),
            actual = parsed
        )
    }

    private fun nestedArrays(
        depth: Int
    ): String = "[".repeat(n = depth) + "]".repeat(n = depth)
}
