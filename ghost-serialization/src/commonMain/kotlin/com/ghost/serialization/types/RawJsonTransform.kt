@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.writer.bytes.FlatByteArrayWriter
import com.ghost.serialization.writer.bytes.GhostJsonWriter
import okio.BufferedSink

private const val MIN_TRANSFORM_CAPACITY = 64

/**
 * Rebuilds this document as [transformer] directs and returns the result in its own array. Scalars,
 * keys, and containers that [transformer] does not open are copied byte for byte; the containers it
 * opens are written without whitespace.
 *
 * @throws GhostJsonException if a value that is read is not valid JSON, or if the result nests deeper
 * than the writer allows.
 * @throws IllegalArgumentException if [transformer] returns a value that does not start as JSON.
 */
@ExperimentalGhostRawJsonApi
fun RawJson.transform(
    transformer: RawJsonTransformer
): RawJson {
    val initialCapacity = maxOf(
        a = storageLength,
        b = MIN_TRANSFORM_CAPACITY
    )
    val buffer = FlatByteArrayWriter(initialCapacity = initialCapacity)
    val writer = GhostJsonWriter(flatBuffer = buffer)
    writer.writeTransformed(
        value = asDocumentRoot(),
        transformer = transformer
    )
    return RawJson.fromUtf8Bytes(bytes = buffer.toByteArray())
}

/**
 * Same as [transform], but writes the result to [sink] as it is produced. [sink] is neither flushed
 * nor closed, and keeps what was written before a failure.
 *
 * @throws GhostJsonException if a value that is read is not valid JSON, or if the result nests deeper
 * than the writer allows.
 * @throws IllegalArgumentException if [transformer] returns a value that does not start as JSON.
 */
@ExperimentalGhostRawJsonApi
fun RawJson.transformTo(
    sink: BufferedSink,
    transformer: RawJsonTransformer
) {
    val writer = GhostJsonWriter(sink = sink)
    writer.writeTransformed(
        value = asDocumentRoot(),
        transformer = transformer
    )
}

@ExperimentalGhostRawJsonApi
private fun RawJson.asDocumentRoot(): RawJson = when (kind()) {
    RawJsonKind.ARRAY, RawJsonKind.OBJECT -> this

    RawJsonKind.BOOLEAN,
    RawJsonKind.INVALID,
    RawJsonKind.NULL,
    RawJsonKind.NUMBER,
    RawJsonKind.STRING -> RawJson.parseUtf8(
        bytes = storage,
        offset = storageOffset,
        length = storageLength
    )
}

@ExperimentalGhostRawJsonApi
private fun GhostJsonWriter.writeTransformed(
    value: RawJson,
    transformer: RawJsonTransformer
) {
    when (value.kind()) {
        RawJsonKind.ARRAY -> writeTransformedArray(
            source = value,
            transformer = transformer
        )

        RawJsonKind.OBJECT -> writeTransformedObject(
            source = value,
            transformer = transformer
        )

        RawJsonKind.BOOLEAN,
        RawJsonKind.NULL,
        RawJsonKind.NUMBER,
        RawJsonKind.STRING -> rawValue(raw = value)

        RawJsonKind.INVALID -> throw IllegalArgumentException("The transformer returned a value that is not JSON")
    }
}

@ExperimentalGhostRawJsonApi
private fun GhostJsonWriter.writeTransformedArray(
    source: RawJson,
    transformer: RawJsonTransformer
) {
    if (!transformer.shouldDescend(value = source)) {
        rawValue(raw = source)
        return
    }
    val elements = buildList {
        source.forEachElement { element -> add(element) }
    }
    beginArray()
    for (element in transformer.transformElements(elements = elements)) {
        writeTransformed(
            value = element,
            transformer = transformer
        )
    }
    endArray()
}

@ExperimentalGhostRawJsonApi
private fun GhostJsonWriter.writeTransformedObject(
    source: RawJson,
    transformer: RawJsonTransformer
) {
    if (!transformer.shouldDescend(value = source)) {
        rawValue(raw = source)
        return
    }
    val cursor = source.memberCursor()
    val members = buildList {
        var member = cursor.nextMemberOrNull()
        while (member != null) {
            add(member)
            member = cursor.nextMemberOrNull()
        }
    }
    beginObject()
    for (member in transformer.transformMembers(members = members)) {
        name(key = member.key)
        writeTransformed(
            value = member.value,
            transformer = transformer
        )
    }
    endObject()
}
