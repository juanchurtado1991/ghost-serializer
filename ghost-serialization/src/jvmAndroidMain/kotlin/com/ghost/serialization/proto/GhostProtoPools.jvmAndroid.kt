package com.ghost.serialization.proto

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.proto.GhostProtoJsonFlatReader
import com.ghost.serialization.take

private val flatProtoReaderPool = ThreadLocal<GhostProtoJsonFlatReader>()

@InternalGhostApi
actual fun <T> ghostProtoInternalUseFlatReader(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    block: (GhostProtoJsonFlatReader) -> T
): T {
    val reader = flatProtoReaderPool.take() ?: GhostProtoJsonFlatReader(rawData = bytes)

    reader.resetSlice(
        buffer = bytes,
        offset = offset,
        length = length
    )

    try {
        return block(reader).also { reader.requireEndOfInput() }
    } finally {
        reader.releaseInput()
        flatProtoReaderPool.set(reader)
    }
}
