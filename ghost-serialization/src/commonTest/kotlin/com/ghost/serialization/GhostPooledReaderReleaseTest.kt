@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.common.GhostHeuristics
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.proto.ghostProtoInternalUseFlatReader
import com.ghost.serialization.yaml.ghostYamlInternalUseFlatReader
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/** Pooled readers drop their input after each call, and errors still report the right location. */
class GhostPooledReaderReleaseTest {

    @Test
    fun bytesReaderReleasesInputAfterSuccessAndFailure() {
        lateinit var pooled: GhostJsonFlatReader
        ghostInternalUseFlatReader(bytes = "1".encodeToByteArray()) { reader ->
            pooled = reader
            reader.nextInt()
        }
        assertEquals(
            expected = 0,
            actual = pooled.rawData.size
        )
        assertFailsWith<GhostJsonException> {
            ghostInternalUseFlatReader(bytes = "x".encodeToByteArray()) { reader -> reader.nextInt() }
        }
        assertEquals(
            expected = 0,
            actual = pooled.rawData.size
        )
    }

    @Test
    fun errorLocationSurvivesLaterDecodes() {
        val malformed = "[1,\n2,\n x]"
        val errors = listOf(
            assertFailsWith<GhostJsonException> { Ghost.deserialize<List<Int>>(malformed.encodeToByteArray()) },
            assertFailsWith<GhostJsonException> { Ghost.deserialize<List<Int>>(malformed) },
            assertFailsWith<GhostJsonException> {
                Ghost.deserializeStreaming<List<Int>>(Buffer().writeUtf8(malformed))
            }
        )
        Ghost.deserialize<List<Int>>("[1,2,3,4,5,6]".encodeToByteArray())
        Ghost.deserialize<List<Int>>("[1,2,3,4,5,6]")
        Ghost.deserializeStreaming<List<Int>>(Buffer().writeUtf8("[1,2,3,4,5,6]"))

        errors.forEach { error ->
            assertEquals(
                expected = 2,
                actual = error.line
            )
            assertEquals(
                expected = 1,
                actual = error.column
            )
        }
    }

    @Test
    fun protoReaderReleasesInput() {
        lateinit var pooled: GhostJsonFlatReader
        ghostProtoInternalUseFlatReader(bytes = "1".encodeToByteArray()) { reader ->
            pooled = reader
            reader.nextInt()
        }
        assertEquals(
            expected = 0,
            actual = pooled.rawData.size
        )
    }

    @Test
    fun streamingReaderReleasesSource() {
        lateinit var pooled: GhostJsonReader
        var sourceDuringCall: Any? = null
        ghostInternalUseSource(source = Buffer().writeUtf8("[]")) { reader ->
            pooled = reader
            sourceDuringCall = reader.source
            reader.skipWhitespace()
            reader.position = 2
            reader.nextTokenByte = -1
        }
        assertNotSame(
            illegal = sourceDuringCall,
            actual = pooled.source
        )
        assertEquals(
            expected = 0,
            actual = pooled.source.size
        )
    }

    @Test
    fun stringReaderReleasesOnlyOversizedInput() {
        lateinit var pooled: GhostJsonStringReader
        val padding = " ".repeat(GhostHeuristics.maxWarmCharWriteBufferCapacity)
        ghostInternalUseStringReader(json = "1$padding") { reader ->
            pooled = reader
            reader.nextNonWhitespace()
        }
        assertTrue(actual = pooled.rawData.isEmpty())
        assertTrue(actual = pooled.rawChars.isEmpty())

        assertEquals(
            expected = 7,
            actual = Ghost.deserialize<Int>("7")
        )
        assertEquals(
            expected = 7,
            actual = Ghost.deserialize<Int>("7")
        )
    }

    @Test
    fun yamlReaderReleasesInput() {
        val pooled = ghostYamlInternalUseFlatReader(bytes = "a: 1".encodeToByteArray()) { reader -> reader }
        assertEquals(
            expected = 0,
            actual = pooled.rawData.size
        )
    }
}
