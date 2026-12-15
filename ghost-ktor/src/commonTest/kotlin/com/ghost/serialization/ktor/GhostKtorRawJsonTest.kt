package com.ghost.serialization.ktor

import com.ghost.serialization.types.RawJson
import io.ktor.serialization.ContentConverter
import io.ktor.util.reflect.typeInfo
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.charsets.Charsets
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A [RawJson] outlives its body, while the buffer the body was read into is reused by the next one. */
class GhostKtorRawJsonTest {

    @Test
    fun jsonBodyKeepsItsRawJsonAfterTheNextBody() = runTest {
        assertFirstSurvivesSecond(converter = GhostContentConverter())
    }

    @Test
    fun protoBodyKeepsItsRawJsonAfterTheNextBody() = runTest {
        assertFirstSurvivesSecond(converter = GhostProtoContentConverter())
    }

    private suspend fun assertFirstSurvivesSecond(converter: ContentConverter) {
        val first = read(converter = converter, json = """{"id":1}""")
        read(converter = converter, json = """{"id":2}""")
        assertEquals(expected = """{"id":1}""", actual = first.bytes.decodeToString())
    }

    private suspend fun read(
        converter: ContentConverter,
        json: String
    ): RawJson = converter.deserialize(
        charset = Charsets.UTF_8,
        typeInfo = typeInfo<RawJson>(),
        content = ByteReadChannel(json)
    ) as RawJson
}
