package com.ghost.serialization.spring

import com.ghost.serialization.Ghost
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.spring.fixture.HelloMessage
import com.ghost.serialization.types.RawJson
import org.junit.jupiter.api.Test
import org.springframework.mock.http.MockHttpInputMessage
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Request bodies share a pooled buffer, so nothing from one request may leak into the next. */
class GhostSpringReusedBufferTest {

    private val converter = GhostHttpMessageConverter()

    @Test
    fun bodiesAroundTheBufferSizesDecodeInFull() {
        for (length in listOf(1, 16_350, 16_384, 16_385, 65_536, 65_537, 600_000)) {
            val expected = HelloMessage(id = length, name = "n".repeat(n = length))
            assertEquals(expected = expected, actual = read(json = Ghost.encodeToString(value = expected)))
        }
    }

    @Test
    fun rawJsonSurvivesTheNextRequest() {
        val first = readRaw(json = """{"id":1}""")
        readRaw(json = """{"id":2}""")
        assertEquals(expected = """{"id":1}""", actual = first.bytes.decodeToString())
    }

    @Test
    fun shortBodyDoesNotSeeTheEndOfALongerOne() {
        read(json = """{"id":1,"name":"a much longer name"}""")
        assertFailsWith<GhostJsonException> { read(json = """{"id":2,"name":"a""") }
        assertEquals(
            expected = HelloMessage(id = 3, name = "b"),
            actual = read(json = """{"id":3,"name":"b"}""")
        )
    }

    private fun read(json: String): Any = converter.read(
        HelloMessage::class.java,
        null,
        MockHttpInputMessage(json.encodeToByteArray())
    )

    private fun readRaw(json: String): RawJson = converter.read(
        RawJson::class.java,
        null,
        MockHttpInputMessage(json.encodeToByteArray())
    ) as RawJson
}
