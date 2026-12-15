package com.ghost.serialization

import com.ghost.serialization.proto.GhostProto
import com.ghost.serialization.types.RawJson
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** A [RawJson] read from a source outlives the pooled buffer that source was read into. */
class GhostRawJsonReusedBufferTest {

    @Test
    fun byteArrayInputIsStillCapturedWithoutCopyingAfterASourceDecode() {
        Ghost.deserialize<RawJson>(source = sourceOf(json = FIRST))
        val input = FIRST.encodeToByteArray()
        val raw = Ghost.deserialize<RawJson>(bytes = input)
        assertSame(expected = input, actual = raw.storage)
    }

    @Test
    fun jsonSourceKeepsItsRawJsonAfterTheNextDecode() {
        val first = Ghost.deserialize<RawJson>(source = sourceOf(json = FIRST))
        Ghost.deserialize<RawJson>(source = sourceOf(json = SECOND))
        assertEquals(expected = FIRST, actual = first.bytes.decodeToString())
    }

    @Test
    fun listElementsKeepTheirRawJsonAfterTheNextDecode() {
        val first = Ghost.deserialize<List<RawJson>>(source = sourceOf(json = "[$FIRST,$FIRST]"))
        Ghost.deserialize<List<RawJson>>(source = sourceOf(json = "[$SECOND,$SECOND]"))
        assertEquals(
            expected = listOf(FIRST, FIRST),
            actual = first.map { it.bytes.decodeToString() }
        )
    }

    @Test
    fun protoSourceKeepsItsRawJsonAfterTheNextDecode() {
        val first = GhostProto.deserialize<RawJson>(source = sourceOf(json = FIRST))
        GhostProto.deserialize<RawJson>(source = sourceOf(json = SECOND))
        assertEquals(expected = FIRST, actual = first.bytes.decodeToString())
    }

    private fun sourceOf(json: String): Buffer = Buffer().writeUtf8(json)

    private companion object {
        const val FIRST = """{"id":1}"""
        const val SECOND = """{"id":2}"""
    }
}
