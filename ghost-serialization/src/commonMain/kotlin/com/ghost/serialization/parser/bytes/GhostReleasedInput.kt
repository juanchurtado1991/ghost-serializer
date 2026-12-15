package com.ghost.serialization.parser.bytes

/** Shared empty input a pooled reader points at between calls, so it holds no payload. */
internal val RELEASED_INPUT = ByteArray(0)
