@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.contract.AbstractGhostSerializer
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.bytes.extensions.readList
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.streaming.nextString
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.parser.strings.nextString
import com.ghost.serialization.parser.yaml.GhostYamlFlatReader
import com.ghost.serialization.proto.ghostProtoInternalUseFlatReader
import com.ghost.serialization.serializers.ListSerializer
import com.ghost.serialization.serializers.StringSerializer
import com.ghost.serialization.writer.bytes.GhostJsonWriter
import com.ghost.serialization.writer.strings.GhostJsonStringWriter
import com.ghost.serialization.yaml.ghostYamlInternalUseFlatReader
import com.ghost.serialization.yaml.ghostYamlInternalUseFlatWriter
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A serializer may call Ghost itself, e.g. for a field that holds JSON inside a string. Readers and writers are
 * pooled per thread, so the inner call must not touch the instance the outer one is still using.
 */
class GhostNestedCallTest {

    private val listSerializer = ListSerializer(itemSerializer = JsonInStringSerializer)
    private val values = listOf("a", "b", "c")
    private val json = """["[\"a\"]","[\"b\"]","[\"c\"]"]"""

    @Test
    fun decodesNestedBytes() {
        assertEquals(
            expected = values,
            actual = Ghost.deserialize(serializer = listSerializer, bytes = json.encodeToByteArray())
        )
    }

    @Test
    fun decodesNestedProto() {
        val decoded = ghostProtoInternalUseFlatReader(bytes = json.encodeToByteArray()) { outer ->
            outer.readList {
                val inner = outer.nextString().encodeToByteArray()
                ghostProtoInternalUseFlatReader(bytes = inner) { reader ->
                    StringListSerializer.deserialize(reader = reader).single()
                }
            }
        }
        assertEquals(expected = values, actual = decoded)
    }

    @Test
    fun decodesNestedStreaming() {
        assertEquals(
            expected = values,
            actual = Ghost.deserializeStreaming(
                serializer = listSerializer,
                source = Buffer().writeUtf8(string = json)
            )
        )
    }

    @Test
    fun decodesNestedString() {
        assertEquals(expected = values, actual = Ghost.deserialize(serializer = listSerializer, json = json))
    }

    @Test
    fun decodesNestedYaml() {
        ghostYamlInternalUseFlatReader(bytes = "outer: 1".encodeToByteArray()) { outer ->
            ghostYamlInternalUseFlatReader(bytes = "inner: 2".encodeToByteArray()) { inner ->
                assertEquals(expected = "inner", actual = firstKey(reader = inner))
            }
            assertEquals(expected = "outer", actual = firstKey(reader = outer))
        }
    }

    @Test
    fun encodesNestedBytes() {
        val encoded = Ghost.encodeToBytes(serializer = listSerializer, value = values)
        assertEquals(expected = json, actual = encoded.decodeToString())
    }

    @Test
    fun encodesNestedSink() {
        val sink = Buffer()
        Ghost.serialize(serializer = listSerializer, sink = sink, value = values)
        assertEquals(expected = json, actual = sink.readUtf8())
    }

    @Test
    fun encodesNestedString() {
        assertEquals(expected = json, actual = Ghost.encodeToString(serializer = listSerializer, value = values))
    }

    @Test
    fun encodesNestedYaml() {
        val encoded = ghostYamlInternalUseFlatWriter { outer, outerBuffer ->
            outer.value(text = "outer")
            ghostYamlInternalUseFlatWriter { inner, innerBuffer ->
                inner.value(text = "inner")
                assertEquals(expected = "\"inner\"", actual = innerBuffer.toStringUtf8())
            }
            outerBuffer.toStringUtf8()
        }
        assertEquals(expected = "\"outer\"", actual = encoded)
    }

    @Test
    fun worksAfterANestedCallFails() {
        val broken = """["[\"a\"]","[1"]"""
        repeat(times = 2) {
            assertFailsWith<Exception> { Ghost.deserialize(serializer = listSerializer, json = broken) }
            assertFailsWith<Exception> {
                Ghost.deserialize(serializer = listSerializer, bytes = broken.encodeToByteArray())
            }
            assertFailsWith<IllegalStateException> {
                Ghost.encodeToBytes(serializer = listSerializer, value = listOf("a", FAILING_VALUE))
            }
            decodesNestedBytes()
            decodesNestedString()
            encodesNestedBytes()
            encodesNestedString()
        }
    }

    private fun firstKey(
        reader: GhostYamlFlatReader
    ): String? {
        reader.beginObject()
        return reader.nextKey()
    }

    private object JsonInStringSerializer : AbstractGhostSerializer<String>() {

        override val typeName: String = "JsonInString"

        override fun deserialize(
            reader: GhostJsonFlatReader
        ): String = Ghost.deserialize(
            serializer = StringListSerializer,
            bytes = reader.nextString().encodeToByteArray()
        ).single()

        override fun deserialize(
            reader: GhostJsonReader
        ): String = Ghost.deserializeStreaming(
            serializer = StringListSerializer,
            source = Buffer().writeUtf8(string = reader.nextString())
        ).single()

        override fun deserialize(
            reader: GhostJsonStringReader
        ): String = Ghost.deserialize(
            serializer = StringListSerializer,
            json = reader.nextString()
        ).single()

        override fun serialize(
            writer: GhostJsonStringWriter,
            value: String
        ) {
            writer.value(text = Ghost.encodeToString(serializer = StringListSerializer, value = listOf(value)))
        }

        override fun serialize(
            writer: GhostJsonWriter,
            value: String
        ) {
            check(value = value != FAILING_VALUE)
            val inner = Ghost.encodeToBytes(serializer = StringListSerializer, value = listOf(value))
            writer.value(text = inner.decodeToString())
        }
    }

    private companion object {
        const val FAILING_VALUE = "fail"
        val StringListSerializer = ListSerializer(itemSerializer = StringSerializer)
    }
}
