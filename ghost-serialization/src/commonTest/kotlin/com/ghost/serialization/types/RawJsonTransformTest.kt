@file:OptIn(ExperimentalGhostRawJsonApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.common.constants.GhostJsonNumericLimits.MAX_DEPTH
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RawJsonTransformTest {

    private val identity = object : AbstractRawJsonTransformer() {}

    @Test
    fun declinedContainersKeepTheirWhitespace() {
        val transformer = object : AbstractRawJsonTransformer() {
            override fun shouldDescend(
                value: RawJson
            ): Boolean = value.kind() == RawJsonKind.OBJECT
        }

        assertEquals(
            expected = """{"a":[ 1, 2 ],"b":{"c":1}}""",
            actual = transformed(
                json = """{ "a" : [ 1, 2 ], "b" : { "c" : 1 } }""",
                transformer = transformer
            )
        )
    }

    @Test
    fun identityOnlyRemovesWhitespace() {
        val json = """ { "n" : [ 1.0 , -0, 1e400, 12345678901234567890 ],
            "a\u0000b" : "x \" y", "" : { }, "e" : [ ], "one" : [ true ], "n" : null } """

        assertEquals(
            expected = """{"n":[1.0,-0,1e400,12345678901234567890],""" +
                """"a\u0000b":"x \" y","":{},"e":[],"one":[true],"n":null}""",
            actual = transformed(
                json = json,
                transformer = identity
            )
        )
    }

    @Test
    fun invalidInputIsRejected() {
        for (json in listOf("", "tru", "[1,]", """{"a":[1 2]}""", "[] []")) {
            assertFailsWith<GhostJsonException>(message = json) {
                transformed(
                    json = json,
                    transformer = identity
                )
            }
        }
    }

    @Test
    fun invalidValueFromTheTransformerIsMisuse() {
        val transformer = object : AbstractRawJsonTransformer() {
            override fun transformElements(
                elements: List<RawJson>
            ): List<RawJson> = listOf(RawJson.fromString(json = "oops"))
        }

        assertFailsWith<IllegalArgumentException> {
            transformed(
                json = "[1]",
                transformer = transformer
            )
        }
    }

    @Test
    fun membersCanBeDroppedAndReordered() {
        val transformer = object : AbstractRawJsonTransformer() {
            override fun transformMembers(
                members: List<RawJsonMember>
            ): List<RawJsonMember> = members.reversed().filterNot { it.value.isJsonNull }
        }

        assertEquals(
            expected = """{"c":{"e":2,"d":1},"a":1}""",
            actual = transformed(
                json = """{"a":1,"b":null,"c":{"d":1,"e":2}}""",
                transformer = transformer
            )
        )
    }

    @Test
    fun nestingUpToTheLimitIsRebuilt() {
        val json = "[".repeat(n = MAX_DEPTH) + "]".repeat(n = MAX_DEPTH)

        assertEquals(
            expected = json,
            actual = transformed(
                json = json,
                transformer = identity
            )
        )
    }

    @Test
    fun outputCanBeLargerThanTheInput() {
        val replacement = RawJson.fromString(json = "\"${"x".repeat(n = 500)}\"")
        val transformer = object : AbstractRawJsonTransformer() {
            override fun transformElements(
                elements: List<RawJson>
            ): List<RawJson> = listOf(replacement, replacement)
        }
        val replacementText = replacement.decodeToString()

        assertEquals(
            expected = "[$replacementText,$replacementText]",
            actual = transformed(
                json = "[]",
                transformer = transformer
            )
        )
    }

    @Test
    fun reordersNestedArrays() {
        val json = """{"a":[1,2,3],"b":{"c":[[1,2],[3,4]]},"d":[5],"e":[]}"""
        val rotatedByNone = """{"a":[3,2,1],"b":{"c":[[4,3],[2,1]]},"d":[5],"e":[]}"""
        val rotatedByOne = """{"a":[1,3,2],"b":{"c":[[1,2],[3,4]]},"d":[5],"e":[]}"""
        val rotatedByMinusOne = """{"a":[2,1,3],"b":{"c":[[1,2],[3,4]]},"d":[5],"e":[]}"""
        val expectedByShift = mapOf(
            0L to rotatedByNone,
            1L to rotatedByOne,
            -1L to rotatedByMinusOne,
            Long.MAX_VALUE to rotatedByOne
        )
        for ((shift, expected) in expectedByShift) {
            assertEquals(
                expected = expected,
                actual = transformed(
                    json = json,
                    transformer = RawJsonReorderTransformer(k = shift)
                ),
                message = "k=$shift"
            )
        }
    }

    @Test
    fun scalarsAreCopied() {
        for (json in listOf("1.0", "\"a\\u0041\"", "true", "null")) {
            assertEquals(
                expected = json,
                actual = transformed(
                    json = " $json ",
                    transformer = identity
                )
            )
        }
    }

    private fun transformed(
        json: String,
        transformer: RawJsonTransformer
    ): String {
        val raw = RawJson.fromString(json = json)
        val sink = Buffer()
        val result = raw.transform(transformer = transformer).decodeToString()
        raw.transformTo(
            sink = sink,
            transformer = transformer
        )
        assertEquals(
            expected = result,
            actual = sink.readUtf8()
        )
        return result
    }
}
