@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.contract.GhostRegistry
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.parser.common.json.prepareUtf8JsonSource
import com.ghost.serialization.parser.common.json.withPreparedUtf8Json
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.writer.bytes.GhostJsonWriter
import com.ghost.serialization.writer.bytes.WriterSinkPair
import com.ghost.serialization.writer.strings.GhostJsonStringWriter
import okio.BufferedSource
import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
private var cachedFlatReader: GhostJsonFlatReader? = null

@ThreadLocal
private var cachedStringReader: GhostJsonStringReader? = null

@ThreadLocal
private var cachedSourceReader: GhostJsonReader? = null

@ThreadLocal
@PublishedApi
internal var cachedWriterPair: WriterSinkPair? = null

@ThreadLocal
@PublishedApi
internal var cachedStringWriterPair: WriterStringPair? = null

/**
 * Takes the cached [WriterSinkPair], reset for a fresh encode; [releaseFlatWriterPair] puts it back. Cached
 * readers and writers leave their variable while in use, so a Ghost call made from inside a serializer gets
 * an instance of its own instead of overwriting the one the outer call is still using.
 */
@PublishedApi
internal fun acquireFlatWriterPair(): WriterSinkPair {
    val pair = cachedWriterPair ?: return WriterSinkPair()
    cachedWriterPair = null
    pair.writer.reset()
    pair.byteWriter.reset()
    return pair
}

@PublishedApi
internal fun releaseFlatWriterPair(
    pair: WriterSinkPair
) {
    pair.byteWriter.reset()
    cachedWriterPair = pair
}

@PublishedApi
internal fun acquireStringWriterPair(): WriterStringPair {
    val pair = cachedStringWriterPair ?: return WriterStringPair()
    cachedStringWriterPair = null
    pair.writer.reset()
    pair.charWriter.reset()
    return pair
}

@PublishedApi
internal fun releaseStringWriterPair(
    pair: WriterStringPair
) {
    pair.charWriter.reset()
    cachedStringWriterPair = pair
}

actual fun discoverRegistries(): Iterable<GhostRegistry> = emptyList()

internal actual val serializerRegistrationHint: String =
    " On Kotlin/Native and Kotlin/Wasm, serializers are linked at compile time by the Ghost Gradle plugin " +
        "(com.ghostserializer.ghost). If the plugin is not applied, or ghost { autoRegistration = false } is set, " +
        "call Ghost.addRegistry(registry = GhostModuleRegistry_<moduleName>.INSTANCE) at startup."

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
        source = pair.byteWriter.array,
        offset = 0,
        byteCount = pair.byteWriter.size
    )
    releaseFlatWriterPair(pair = pair)
}

@InternalGhostApi
actual inline fun ghostInternalEncodeToString(
    crossinline block: (GhostJsonStringWriter) -> Unit
): String {
    val pair = acquireStringWriterPair()
    block(pair.writer)
    val result = pair.charWriter.array.concatToString(
        startIndex = 0,
        endIndex = pair.charWriter.size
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
    pair.byteWriter.reset()

    return result
}

actual fun <T> ghostInternalUseFlatReader(
    bytes: ByteArray,
    limit: Int,
    block: (GhostJsonFlatReader) -> T
): T {
    return withPreparedUtf8Json(bytes = bytes, limit = limit) { data, offset, length ->
        val reader = cachedFlatReader ?: GhostJsonFlatReader(rawData = data)
        cachedFlatReader = null

        reader.resetSlice(buffer = data, offset = offset, length = length)
        try {
            block(reader).also { reader.requireEndOfInput() }
        } finally {
            reader.releaseInput()
            cachedFlatReader = reader
        }
    }
}

actual fun <T> ghostInternalUseSource(
    source: BufferedSource,
    block: (GhostJsonReader) -> T
): T {
    val reader = cachedSourceReader ?: GhostJsonReader(okioSource = source)
    cachedSourceReader = null

    reader.reset(okioSource = prepareUtf8JsonSource(source = source))
    try {
        return block(reader).also { reader.requireEndOfInput() }
    } finally {
        reader.releaseInput()
        cachedSourceReader = reader
    }
}

actual fun <T> ghostInternalUseStringReader(
    json: String,
    block: (GhostJsonStringReader) -> T
): T {
    val reader = cachedStringReader ?: GhostJsonStringReader(rawData = json)
    cachedStringReader = null

    reader.reset(newData = json)
    try {
        return block(reader).also { reader.requireEndOfInput() }
    } finally {
        reader.releaseInput()
        cachedStringReader = reader
    }
}
