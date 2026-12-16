@file:Suppress("NOTHING_TO_INLINE")

package com.ghost.serialization.writer.common

import com.ghost.serialization.parser.common.GhostFormatUtils
import com.ghost.serialization.parser.common.json.isUnsignedLess
import com.ghost.serialization.parser.common.json.unsignedMultiplyHigh
import com.ghost.serialization.parser.common.constants.GhostJsonTokens as TOK
import com.ghost.serialization.parser.common.constants.GhostJsonWriterConstants as WR
import com.ghost.serialization.parser.common.json.GhostEiselLemirePowers as POW

/**
 * Shortest decimal that reads back as the same [Double], written without allocating: Raffaello Giulietti's
 * Schubfach ("The Schubfach way to render doubles", 2020), the algorithm of the JDK's `Double.toString`
 * since 19. The layout is also the JDK's (`1.0E-5`, `0.001`, `1.2345678E7`), so the text is the same on
 * every platform.
 *
 * A double is `c * 2^q`. The decimals that round to it lie between the midpoints to its neighbours, so the
 * value and both midpoints are scaled by one power of ten (`10^-k`, from the table [POW] already holds for
 * parsing) to integers whose last two bits are a fraction; the shortest candidate inside wins. [roundToOdd]
 * keeps a sticky bit for the discarded part, which makes those integer comparisons exact. The table is
 * truncated while the algorithm needs it rounded up, hence the increment for powers it cannot hold exactly.
 *
 * [shortestDigits] packs its result as `(digits shl 1) or wasScaledUp`: the digits fit in 57 bits, and the
 * flag says the decimal exponent is `k + 1` instead of `k`.
 */
internal object GhostSchubfach {

    private const val DOUBLE_EXPONENT_MASK = 0x7FF
    private const val DOUBLE_MANTISSA_BITS = 52
    private const val DOUBLE_MANTISSA_MASK = 0x000F_FFFF_FFFF_FFFFL
    private const val DOUBLE_IMPLICIT_BIT = 0x0010_0000_0000_0000L
    private const val DOUBLE_EXPONENT_OFFSET = 1075

    private const val LOG10_OF_2_Q22 = 1_262_611
    private const val LOG10_OF_4_THIRDS_Q22 = 524_031
    private const val Q22_SHIFT = 22
    private const val LOG2_OF_10_Q19 = 1_741_647
    private const val Q19_SHIFT = 19

    private const val MAX_EXACT_POWER = 55
    private const val FRACTION_BITS = 2
    private const val HALF_UNIT = 2L
    private const val ONE_UNIT = 4L
    private const val TEN_UNITS = 40L

    private const val MIN_PLAIN_POINT = -2
    private const val MAX_PLAIN_POINT = 7
    private const val LOG10_OF_2_Q12 = 1233
    private const val Q12_SHIFT = 12
    private const val MAX_POWER_OF_TEN = 18

    private val POWERS_OF_TEN = LongArray(MAX_POWER_OF_TEN + 1).also { powers ->
        powers[0] = 1L
        for (i in 1..MAX_POWER_OF_TEN) powers[i] = powers[i - 1] * WR.BASE_TEN
    }

    /**
     * Writes [value] into [scratch] at [offset] and returns the bytes written (at most 24), or
     * [GhostDoubleFormatter.FALLBACK_REQUIRED] for zero, subnormal and non-finite values.
     */
    fun write(
        value: Double,
        scratch: ByteArray,
        offset: Int
    ): Int {
        val bits = value.toRawBits()
        val biasedExponent = (bits ushr DOUBLE_MANTISSA_BITS).toInt() and DOUBLE_EXPONENT_MASK
        val isUnsupported = biasedExponent == 0 || biasedExponent == DOUBLE_EXPONENT_MASK
        if (isUnsupported) return GhostDoubleFormatter.FALLBACK_REQUIRED

        val mantissa = bits and DOUBLE_MANTISSA_MASK
        val binaryExponent = biasedExponent - DOUBLE_EXPONENT_OFFSET
        val isLowerNeighbourCloser = mantissa == 0L && biasedExponent > 1
        val logCorrection = if (isLowerNeighbourCloser) LOG10_OF_4_THIRDS_Q22 else 0
        val decimalExponent = (binaryExponent * LOG10_OF_2_Q22 - logCorrection) shr Q22_SHIFT

        val packed = shortestDigits(
            significand = mantissa or DOUBLE_IMPLICIT_BIT,
            binaryExponent = binaryExponent,
            decimalExponent = decimalExponent,
            isLowerNeighbourCloser = isLowerNeighbourCloser
        )
        var digits = packed ushr 1
        var exponent = decimalExponent + (packed and 1L).toInt()
        while (digits % WR.BASE_TEN == 0L) {
            digits /= WR.BASE_TEN
            exponent++
        }

        var position = offset
        if (bits < 0) scratch[position++] = TOK.MINUS
        return layOut(
            digits = digits,
            exponent = exponent,
            scratch = scratch,
            start = position
        ) - offset
    }

    private fun shortestDigits(
        significand: Long,
        binaryExponent: Int,
        decimalExponent: Int,
        isLowerNeighbourCloser: Boolean
    ): Long {
        val power = -decimalExponent
        val tableIndex = power - POW.MIN_EXPONENT
        var powerHigh = POW.HIGH[tableIndex]
        var powerLow = POW.LOW[tableIndex]
        val isTruncatedPower = power !in 0..MAX_EXACT_POWER
        if (isTruncatedPower) {
            powerLow++
            if (powerLow == 0L) powerHigh++
        }

        val shift = binaryExponent + ((power * LOG2_OF_10_Q19) shr Q19_SHIFT) + 1
        val scaled = significand shl FRACTION_BITS
        val lowerGap = if (isLowerNeighbourCloser) 1L else HALF_UNIT
        val lowerBound = roundToOdd(powerHigh = powerHigh, powerLow = powerLow, factor = (scaled - lowerGap) shl shift)
        val exact = roundToOdd(powerHigh = powerHigh, powerLow = powerLow, factor = scaled shl shift)
        val upperBound = roundToOdd(powerHigh = powerHigh, powerLow = powerLow, factor = (scaled + HALF_UNIT) shl shift)

        // A midpoint itself rounds to the even significand, so only then is the interval closed.
        val openInterval = significand and 1L
        val lowest = lowerBound + openInterval
        val highest = upperBound - openInterval
        val units = exact ushr FRACTION_BITS

        val tens = units / WR.BASE_TEN
        val isTensInside = lowest <= tens * TEN_UNITS
        val isNextTensInside = tens * TEN_UNITS + TEN_UNITS <= highest
        if (isTensInside != isNextTensInside) {
            val shorter = if (isNextTensInside) tens + 1 else tens
            return (shorter shl 1) or 1L
        }

        val isUnitsInside = lowest <= units * ONE_UNIT
        val isNextUnitsInside = units * ONE_UNIT + ONE_UNIT <= highest
        if (isUnitsInside != isNextUnitsInside) {
            return (if (isNextUnitsInside) units + 1 else units) shl 1
        }
        val midpoint = units * ONE_UNIT + HALF_UNIT
        val isRoundedUp = exact > midpoint || (exact == midpoint && (units and 1L) != 0L)
        return (if (isRoundedUp) units + 1 else units) shl 1
    }

    /** High 64 bits of the 192-bit product, with the lowest bit set when anything below was discarded. */
    private inline fun roundToOdd(
        powerHigh: Long,
        powerLow: Long,
        factor: Long
    ): Long {
        val middle = powerHigh * factor
        val sum = middle + unsignedMultiplyHigh(left = powerLow, right = factor)
        val carry = if (isUnsignedLess(left = sum, right = middle)) 1L else 0L
        val high = unsignedMultiplyHigh(left = powerHigh, right = factor) + carry
        val isInexact = (sum ushr 1) != 0L
        return if (isInexact) high or 1L else high
    }

    /** Writes `digits * 10^exponent` from [start], plain between 1e-3 and 1e7 and scientific outside; returns the end. */
    private fun layOut(
        digits: Long,
        exponent: Int,
        scratch: ByteArray,
        start: Int
    ): Int {
        val digitCount = digitCount(value = digits)
        val pointPosition = digitCount + exponent
        return when {
            pointPosition !in MIN_PLAIN_POINT..MAX_PLAIN_POINT -> writeScientific(
                digits = digits,
                digitCount = digitCount,
                exponent = pointPosition - 1,
                scratch = scratch,
                start = start
            )

            pointPosition <= 0 -> {
                var position = start
                scratch[position++] = TOK.ZERO
                scratch[position++] = TOK.DOT
                repeat(times = -pointPosition) { scratch[position++] = TOK.ZERO }
                writeDigits(value = digits, count = digitCount, scratch = scratch, end = position + digitCount)
                position + digitCount
            }

            else -> writePointed(
                digits = digits,
                digitCount = digitCount,
                integerDigits = pointPosition,
                scratch = scratch,
                start = start
            )
        }
    }

    private fun writeScientific(
        digits: Long,
        digitCount: Int,
        exponent: Int,
        scratch: ByteArray,
        start: Int
    ): Int {
        var position = writePointed(
            digits = digits,
            digitCount = digitCount,
            integerDigits = 1,
            scratch = scratch,
            start = start
        )
        scratch[position++] = EXPONENT_MARK
        if (exponent < 0) scratch[position++] = TOK.MINUS
        val magnitude = (if (exponent < 0) -exponent else exponent).toLong()
        val magnitudeDigits = digitCount(value = magnitude)
        position += magnitudeDigits
        writeDigits(value = magnitude, count = magnitudeDigits, scratch = scratch, end = position)
        return position
    }

    /** Writes [digits] with a point after the first [integerDigits], padding to at least one digit after it. */
    private fun writePointed(
        digits: Long,
        digitCount: Int,
        integerDigits: Int,
        scratch: ByteArray,
        start: Int
    ): Int {
        val missingDigits = integerDigits + 1 - digitCount
        val padded = if (missingDigits > 0) digits * POWERS_OF_TEN[missingDigits] else digits
        val fractionDigits = if (missingDigits > 0) 1 else digitCount - integerDigits
        val integerPart = padded / POWERS_OF_TEN[fractionDigits]
        val pointIndex = start + integerDigits
        val end = pointIndex + 1 + fractionDigits
        writeDigits(value = integerPart, count = integerDigits, scratch = scratch, end = pointIndex)
        scratch[pointIndex] = TOK.DOT
        writeDigits(
            value = padded - integerPart * POWERS_OF_TEN[fractionDigits],
            count = fractionDigits,
            scratch = scratch,
            end = end
        )
        return end
    }

    /** Writes the low [count] decimal digits of [value], zero-padded, so that they finish right before [end]. */
    private fun writeDigits(
        value: Long,
        count: Int,
        scratch: ByteArray,
        end: Int
    ) {
        var remaining = value
        var position = end
        var left = count
        while (left >= 2) {
            val quotient = remaining / WR.BASE_HUNDRED
            val pair = (remaining - quotient * WR.BASE_HUNDRED).toInt()
            scratch[--position] = GhostFormatUtils.DIGIT_ONES[pair]
            scratch[--position] = GhostFormatUtils.DIGIT_TENS[pair]
            remaining = quotient
            left -= 2
        }
        if (left == 1) scratch[--position] = GhostFormatUtils.DIGIT_ONES[remaining.toInt()]
    }

    private inline fun digitCount(value: Long): Int {
        val estimate = ((Long.SIZE_BITS - value.countLeadingZeroBits()) * LOG10_OF_2_Q12) shr Q12_SHIFT
        return if (value < POWERS_OF_TEN[estimate]) estimate else estimate + 1
    }

    private const val EXPONENT_MARK = 'E'.code.toByte()
}
