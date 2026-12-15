package com.ghost.serialization.writer

import com.ghost.serialization.writer.common.GhostDoubleFormatter
import com.ghost.serialization.writer.common.GhostSchubfach
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks [GhostSchubfach] against the JVM: the text always reads back to the same bits and is never longer
 * than `Double.toString`. From JDK 19 on, `Double.toString` is the same algorithm and the text must be equal;
 * older JDKs print some values with more digits than needed.
 */
class GhostSchubfachTest {

    private val scratch = ByteArray(SCRATCH_SIZE)
    private val isShortestJdk = Runtime.version().feature() >= FIRST_SHORTEST_JDK

    @Test
    fun everyPowerOfTenAndItsNeighbours() {
        for (exponent in -307..308) {
            checkWithNeighbours(value = "1e$exponent".toDouble())
        }
    }

    @Test
    fun everyPowerOfTwoAndItsNeighbours() {
        for (exponent in -1022..1023) {
            checkWithNeighbours(value = Math.scalb(1.0, exponent))
        }
    }

    @Test
    fun leavesZeroSubnormalAndNonFiniteToTheCaller() {
        val unsupported = listOf(
            0.0,
            -0.0,
            Double.MIN_VALUE,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
        )
        for (value in unsupported) {
            assertEquals(
                expected = GhostDoubleFormatter.FALLBACK_REQUIRED,
                actual = GhostSchubfach.write(value = value, scratch = scratch, offset = 0)
            )
        }
    }

    @Test
    fun randomBitsAndRandomCoordinates() {
        val random = Random(seed = 20261215)
        repeat(times = 500_000) {
            check(value = Double.fromBits(bits = random.nextLong()))
            check(value = random.nextDouble(from = -180.0, until = 180.0))
        }
    }

    private fun check(value: Double) {
        val isSupported = value.isFinite() && Math.abs(value) >= java.lang.Double.MIN_NORMAL
        if (!isSupported) return
        val length = GhostSchubfach.write(value = value, scratch = scratch, offset = 0)
        val text = String(scratch, 0, length, Charsets.ISO_8859_1)
        val platformText = value.toString()
        assertEquals(expected = value.toRawBits(), actual = text.toDouble().toRawBits(), message = text)
        assertTrue(actual = text.length <= platformText.length, message = "$text vs $platformText")
        if (isShortestJdk) {
            assertEquals(expected = platformText, actual = text)
        }
    }

    private fun checkWithNeighbours(value: Double) {
        check(value = value)
        check(value = Math.nextUp(value))
        check(value = Math.nextDown(value))
    }

    private companion object {
        const val FIRST_SHORTEST_JDK = 19
        const val SCRATCH_SIZE = 32
    }
}
