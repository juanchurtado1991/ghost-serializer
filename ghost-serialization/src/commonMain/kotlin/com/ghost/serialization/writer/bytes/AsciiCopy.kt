package com.ghost.serialization.writer.bytes

/** Copies the first [length] chars of [this], all of them ASCII, into [dest] as one byte each. */
internal expect fun String.copyAsciiToByteArray(
    dest: ByteArray,
    destOffset: Int,
    length: Int
)
