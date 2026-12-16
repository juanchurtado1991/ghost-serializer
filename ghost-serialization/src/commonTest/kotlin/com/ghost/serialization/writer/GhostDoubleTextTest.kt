package com.ghost.serialization.writer

import com.ghost.serialization.Ghost
import kotlin.test.Test
import kotlin.test.assertEquals

/** A double is written with the same shortest text on every platform and by both in-memory writers. */
class GhostDoubleTextTest {

    @Test
    fun writesTheShortestText() {
        for ((value, text) in EXPECTED) {
            assertWritten(value = value, text = text)
            assertWritten(value = -value, text = "-$text")
        }
    }

    private fun assertWritten(
        value: Double,
        text: String
    ) {
        val expected = "[$text]"
        val values = listOf(value)
        assertEquals(expected = expected, actual = Ghost.encodeToString(value = values))
        assertEquals(expected = expected, actual = Ghost.encodeToBytes(value = values).decodeToString())
        assertEquals(expected = values, actual = Ghost.deserialize<List<Double>>(json = expected))
    }

    private companion object {
        val EXPECTED = listOf(
            0.1 + 0.2 to "0.30000000000000004",
            1.0 / 3.0 to "0.3333333333333333",
            34.60373712345678 to "34.60373712345678",
            0.001 to "0.001",
            0.0012345678912345 to "0.0012345678912345",
            0.00012345678912345 to "1.2345678912345E-4",
            1e-10 to "1.0E-10",
            1.5e-12 to "1.5E-12",
            1234567.1234567892 to "1234567.1234567892",
            123456789.01234567 to "1.2345678901234567E8",
            1e23 to "1.0E23",
            9007199254740994.0 to "9.007199254740994E15",
            1.2345e100 to "1.2345E100",
            2.2250738585072014E-308 to "2.2250738585072014E-308",
            Double.MAX_VALUE to "1.7976931348623157E308"
        )
    }
}
