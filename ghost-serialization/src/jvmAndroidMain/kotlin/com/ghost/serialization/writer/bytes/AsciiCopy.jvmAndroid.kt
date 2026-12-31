package com.ghost.serialization.writer.bytes

/**
 * The deprecated `getBytes` keeps the low byte of each char, which is exact for ASCII, and is a
 * plain array copy for a Latin-1 string.
 */
@Suppress("DEPRECATION", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
internal actual fun String.copyAsciiToByteArray(
    dest: ByteArray,
    destOffset: Int,
    length: Int
) {
    (this as java.lang.String).getBytes(0, length, dest, destOffset)
}
