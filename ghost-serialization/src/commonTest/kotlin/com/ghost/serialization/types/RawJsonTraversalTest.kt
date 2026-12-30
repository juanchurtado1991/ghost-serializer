@file:OptIn(ExperimentalGhostRawJsonApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.writer.bytes.GhostJsonWriter
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class RawJsonTraversalTest {

    @Test
    fun emptyContainersHaveNoChildren() {
        assertEquals(
            expected = emptyList(),
            actual = elementsOf(json = "[ ]")
        )
        assertEquals(
            expected = emptyList(),
            actual = membersOf(raw = RawJson.fromString(json = "{ }"))
        )
    }

    @Test
    fun keysAreComparedByTheirWrittenBytes() {
        val members = membersOf(raw = RawJson.fromString(json = """{"a":1,"a":1,"\u0061":1}"""))

        assertEquals(
            expected = members[0],
            actual = members[1]
        )
        assertEquals(
            expected = members[0].hashCode(),
            actual = members[1].hashCode()
        )
        assertNotEquals(
            illegal = members[0].key,
            actual = members[2].key
        )
        assertEquals(
            expected = "a",
            actual = members[2].key.decodeToString()
        )
    }

    @Test
    fun keysKeepTheirEscapesWhenWrittenBack() {
        val json = """{"a\u0000b":1,"\"":2,"":3,"\/é":4}"""
        val members = membersOf(raw = RawJson.fromString(json = json))
        val sink = Buffer()
        val writer = GhostJsonWriter(sink = sink)
        writer.beginObject()
        for (member in members) {
            writer.name(key = member.key).rawValue(raw = member.value)
        }
        writer.endObject()

        assertEquals(
            expected = json,
            actual = sink.readUtf8()
        )
        assertEquals(
            expected = listOf("a\u0000b", "\"", "", "/é"),
            actual = members.map { it.key.decodeToString() }
        )
    }

    @Test
    fun malformedContainersAreRejectedDuringTheWalk() {
        for (json in listOf("[1,]", "[1 2]", "[1", "[tru]", "[1] x", "[,1]")) {
            assertFailsWith<GhostJsonException>(message = json) {
                elementsOf(json = json)
            }
        }
        for (json in listOf("""{"a" 1}""", """{"a":1,}""", """{"a":1""", "{a:1}", """{"a":1} x""")) {
            assertFailsWith<GhostJsonException>(message = json) {
                membersOf(raw = RawJson.fromString(json = json))
            }
        }
    }

    @Test
    fun visitsElementsInOrder() {
        assertEquals(
            expected = listOf("1.0", "\"a,]\"", "[2, 3]", "{\"k\": null}", "-0"),
            actual = elementsOf(json = """ [ 1.0 , "a,]",[2, 3], {"k": null},-0 ] """)
        )
    }

    @Test
    fun visitsMembersOfASliceWithoutCopying() {
        val buffer = """[0,{"a": 1, "b" :[2]},9]""".encodeToByteArray()
        val slice = RawJson.fromBufferSlice(
            buffer = buffer,
            offset = 3,
            length = 18
        )
        val members = membersOf(raw = slice)

        assertEquals(
            expected = listOf("a" to "1", "b" to "[2]"),
            actual = members.map { it.key.decodeToString() to it.value.decodeToString() }
        )
        assertSame(
            expected = buffer,
            actual = members.last().value.storage
        )
    }

    @Test
    fun wrongKindIsMisuse() {
        for (json in listOf("{}", "1", "\"[]\"", "null", "")) {
            assertFailsWith<IllegalArgumentException>(message = json) {
                elementsOf(json = json)
            }
        }
        for (json in listOf("[]", "1", "\"{}\"", "null", "")) {
            assertFailsWith<IllegalArgumentException>(message = json) {
                membersOf(raw = RawJson.fromString(json = json))
            }
        }
    }

    private fun elementsOf(
        json: String
    ): List<String> = buildList {
        RawJson.fromString(json = json).forEachElement { element -> add(element.decodeToString()) }
    }

    private fun membersOf(
        raw: RawJson
    ): List<RawJsonMember> = buildList {
        raw.forEachMember { key, value ->
            val member = RawJsonMember(
                key = key,
                value = value
            )
            add(member)
        }
    }
}
