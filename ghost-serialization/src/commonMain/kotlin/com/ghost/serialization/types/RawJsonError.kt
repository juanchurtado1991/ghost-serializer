@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader

internal fun throwRawJsonError(
    storage: ByteArray,
    sliceStart: Int,
    limit: Int,
    message: String,
    position: Int
): Nothing {
    val reader = GhostJsonFlatReader(rawData = storage)
    reader.resetSlice(
        buffer = storage,
        offset = sliceStart,
        length = limit - sliceStart
    )
    reader.position = position
    reader.throwError(message = message)
}
