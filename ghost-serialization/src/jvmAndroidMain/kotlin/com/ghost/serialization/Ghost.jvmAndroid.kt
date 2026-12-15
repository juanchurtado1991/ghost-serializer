@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.common.json.prepareUtf8JsonSource
import com.ghost.serialization.parser.common.json.withPreparedUtf8Json
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.writer.bytes.GhostJsonWriter
import com.ghost.serialization.writer.bytes.WriterSinkPair
import com.ghost.serialization.writer.strings.GhostJsonStringWriter
import okio.BufferedSource
import java.util.concurrent.ConcurrentHashMap

private val flatReaderPool = ThreadLocal<GhostJsonFlatReader>()
private val stringReaderPool = ThreadLocal<GhostJsonStringReader>()
private val sourceReaderPool = ThreadLocal<GhostJsonReader>()

@PublishedApi
internal val writerPool = ThreadLocal<WriterSinkPair>()

/**
 * Takes this thread's [WriterSinkPair] out of the pool, reset for a fresh encode; [releaseFlatWriterPair]
 * puts it back. The buffer survives across calls so it only grows once and stays warm.
 */
@PublishedApi
internal fun acquireFlatWriterPair(): WriterSinkPair {
    val pair = writerPool.take() ?: return WriterSinkPair()
    pair.writer.reset()
    pair.byteWriter.reset()
    return pair
}

@PublishedApi
internal fun releaseFlatWriterPair(
    pair: WriterSinkPair
) {
    pair.byteWriter.reset()
    writerPool.set(pair)
}

actual fun <K, V> createAtomicMap(): MutableMap<K, V> = ConcurrentHashMap()

actual fun <T> runSynchronized(lock: Any, block: () -> T): T = synchronized(lock, block)

@PublishedApi
internal val stringWriterPool = ThreadLocal<WriterStringPair>()

@PublishedApi
internal fun acquireStringWriterPair(): WriterStringPair {
    val pair = stringWriterPool.take() ?: return WriterStringPair()
    pair.writer.reset()
    pair.charWriter.reset()
    return pair
}

@PublishedApi
internal fun releaseStringWriterPair(
    pair: WriterStringPair
) {
    pair.charWriter.reset()
    stringWriterPool.set(pair)
}

@InternalGhostApi
actual inline fun ghostInternalEncodeAndDiscard(
    crossinline block: (GhostJsonWriter) -> Unit
) {
    val pair = acquireFlatWriterPair()
    block(pair.writer)
    releaseFlatWriterPair(pair = pair)
}

@InternalGhostApi
actual inline fun ghostInternalEncodeAndDrainTo(
    sink: okio.BufferedSink,
    crossinline block: (GhostJsonWriter) -> Unit
) {
    val pair = acquireFlatWriterPair()
    block(pair.writer)
    sink.write(
        pair.byteWriter.array,
        0,
        pair.byteWriter.size
    )
    releaseFlatWriterPair(pair = pair)
}

@InternalGhostApi
actual inline fun ghostInternalEncodeToString(
    crossinline block: (GhostJsonStringWriter) -> Unit
): String {
    val pair = acquireStringWriterPair()
    block(pair.writer)
    val result = String(
        pair.charWriter.array,
        0,
        pair.charWriter.size
    )
    releaseStringWriterPair(pair = pair)
    return result
}

@InternalGhostApi
actual inline fun ghostInternalEncodeWithWriter(
    crossinline block: (GhostJsonWriter) -> Unit
): ByteArray {
    val pair = acquireFlatWriterPair()
    block(pair.writer)
    val result = pair.byteWriter.toByteArray()
    releaseFlatWriterPair(pair = pair)
    return result
}

actual fun <T> ghostInternalUseFlatReader(
    bytes: ByteArray,
    limit: Int,
    block: (GhostJsonFlatReader) -> T
): T {
    return withPreparedUtf8Json(bytes = bytes, limit = limit) { data, offset, length ->
        val reader = flatReaderPool.take() ?: GhostJsonFlatReader(rawData = data)

        reader.resetSlice(buffer = data, offset = offset, length = length)
        try {
            block(reader).also { reader.requireEndOfInput() }
        } finally {
            reader.releaseInput()
            flatReaderPool.set(reader)
        }
    }
}

actual fun <T> ghostInternalUseSource(
    source: BufferedSource,
    block: (GhostJsonReader) -> T
): T {
    val reader = sourceReaderPool.take() ?: GhostJsonReader(source)

    reader.reset(prepareUtf8JsonSource(source = source))
    try {
        return block(reader).also { reader.requireEndOfInput() }
    } finally {
        reader.releaseInput()
        sourceReaderPool.set(reader)
    }
}

actual fun <T> ghostInternalUseStringReader(
    json: String,
    block: (GhostJsonStringReader) -> T
): T {
    val reader = stringReaderPool.take() ?: GhostJsonStringReader(rawData = json)

    reader.reset(json)
    try {
        return block(reader).also { reader.requireEndOfInput() }
    } finally {
        reader.releaseInput()
        stringReaderPool.set(reader)
    }
}
