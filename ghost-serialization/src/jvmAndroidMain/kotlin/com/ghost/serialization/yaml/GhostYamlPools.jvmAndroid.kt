@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.yaml

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.bytes.RELEASED_INPUT
import com.ghost.serialization.parser.yaml.GhostYamlFlatReader
import com.ghost.serialization.parser.yaml.reset
import com.ghost.serialization.writer.bytes.FlatByteArrayWriter
import com.ghost.serialization.writer.yaml.GhostYamlWriter
import com.ghost.serialization.take

private val flatReaderPool = ThreadLocal<GhostYamlFlatReader>()
private val flatWriterPool = ThreadLocal<GhostYamlWriter>()
private val flatWriterBufferPool = ThreadLocal<FlatByteArrayWriter>()

@InternalGhostApi
actual fun <T> ghostYamlInternalUseFlatReader(
    bytes: ByteArray,
    block: (GhostYamlFlatReader) -> T
): T {
    val pooled = flatReaderPool.take()
    pooled?.reset(newData = bytes)
    val reader = pooled ?: GhostYamlFlatReader(rawData = bytes)
    try {
        return block(reader)
    } finally {
        reader.reset(newData = RELEASED_INPUT)
        flatReaderPool.set(reader)
    }
}

@InternalGhostApi
actual fun <T> ghostYamlInternalUseFlatWriter(
    block: (GhostYamlWriter, FlatByteArrayWriter) -> T
): T {
    var writer = flatWriterPool.take()
    var buffer = flatWriterBufferPool.take()
    if (writer == null || buffer == null) {
        buffer = FlatByteArrayWriter()
        writer = GhostYamlWriter(flatBuffer = buffer)
    } else {
        writer.reset()
        buffer.reset()
    }
    try {
        return block(writer, buffer)
    } finally {
        flatWriterPool.set(writer)
        flatWriterBufferPool.set(buffer)
    }
}
