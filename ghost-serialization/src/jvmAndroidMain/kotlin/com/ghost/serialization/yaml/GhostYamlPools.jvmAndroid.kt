@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.yaml

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.bytes.RELEASED_INPUT
import com.ghost.serialization.parser.yaml.GhostYamlFlatReader
import com.ghost.serialization.parser.yaml.reset
import com.ghost.serialization.writer.bytes.FlatByteArrayWriter
import com.ghost.serialization.writer.yaml.GhostYamlWriter

private val flatReaderPool = ThreadLocal<GhostYamlFlatReader>()
private val flatWriterPool = ThreadLocal<GhostYamlWriter>()
private val flatWriterBufferPool = ThreadLocal<FlatByteArrayWriter>()

@InternalGhostApi
actual fun <T> ghostYamlInternalUseFlatReader(
    bytes: ByteArray,
    block: (GhostYamlFlatReader) -> T
): T {
    var reader = flatReaderPool.get()
    if (reader == null) {
        reader = GhostYamlFlatReader(rawData = bytes)
        flatReaderPool.set(reader)
    } else {
        reader.reset(newData = bytes)
    }
    try {
        return block(reader)
    } finally {
        reader.reset(newData = RELEASED_INPUT)
    }
}

@InternalGhostApi
actual fun <T> ghostYamlInternalUseFlatWriter(
    block: (GhostYamlWriter, FlatByteArrayWriter) -> T
): T {
    var writer = flatWriterPool.get()
    var buffer = flatWriterBufferPool.get()
    if (writer == null || buffer == null) {
        buffer = FlatByteArrayWriter()
        writer = GhostYamlWriter(flatBuffer = buffer)
        flatWriterPool.set(writer)
        flatWriterBufferPool.set(buffer)
    } else {
        writer.reset()
        buffer.reset()
    }
    return block(writer, buffer)
}
