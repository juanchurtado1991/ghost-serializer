package com.ghost.serialization.writer.bytes

private const val UNROLLED_CHARS = 4

/** Four chars per iteration, for instruction-level parallelism. */
internal actual fun String.copyAsciiToByteArray(
    dest: ByteArray,
    destOffset: Int,
    length: Int
) {
    var writeIndex = destOffset
    var charIndex = 0
    while (charIndex + UNROLLED_CHARS <= length) {
        dest[writeIndex] = this[charIndex].code.toByte()
        dest[writeIndex + 1] = this[charIndex + 1].code.toByte()
        dest[writeIndex + 2] = this[charIndex + 2].code.toByte()
        dest[writeIndex + 3] = this[charIndex + 3].code.toByte()
        writeIndex += UNROLLED_CHARS
        charIndex += UNROLLED_CHARS
    }
    while (charIndex < length) {
        dest[writeIndex++] = this[charIndex++].code.toByte()
    }
}
