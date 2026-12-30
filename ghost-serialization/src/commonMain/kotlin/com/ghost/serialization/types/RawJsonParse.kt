package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.common.json.captureJsonValueScan
import com.ghost.serialization.parser.common.json.skipCaptureWhitespace
import com.ghost.serialization.parser.common.constants.GhostJsonErrorMessages as EM
import com.ghost.serialization.parser.common.constants.GhostJsonTokens as TOK

/**
 * Validates that the range holds exactly one JSON value, optionally surrounded by whitespace, and
 * returns that value as a slice of [bytes] without the whitespace. Nothing is copied, so [bytes]
 * must not change while the result is in use.
 *
 * The grammar is checked, not the text encoding: malformed UTF-8 inside a string is kept as is.
 *
 * @throws GhostJsonException if the range is empty, is not valid JSON, has content after the value,
 * or nests deeper than the reader allows.
 * @throws IllegalArgumentException if [offset] and [length] do not describe a range of [bytes].
 */
@ExperimentalGhostRawJsonApi
fun RawJson.Companion.parseUtf8(
    bytes: ByteArray,
    offset: Int = 0,
    length: Int = bytes.size - offset
): RawJson = parseDocument(
    bytes = bytes,
    offset = offset,
    length = length,
    onError = { message, position ->
        throwRawJsonError(
            storage = bytes,
            sliceStart = offset,
            limit = offset + length,
            message = message,
            position = position
        )
    }
)

/**
 * Same as [parseUtf8], but returns `null` for a range that is not one valid JSON value. No exception
 * is created for it, so rejecting malformed input stays cheap.
 *
 * @throws IllegalArgumentException if [offset] and [length] do not describe a range of [bytes].
 */
@ExperimentalGhostRawJsonApi
fun RawJson.Companion.parseUtf8OrNull(
    bytes: ByteArray,
    offset: Int = 0,
    length: Int = bytes.size - offset
): RawJson? = parseDocument(
    bytes = bytes,
    offset = offset,
    length = length,
    onError = { _, _ -> return null }
)

private inline fun parseDocument(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    onError: (message: String, position: Int) -> Nothing
): RawJson {
    val isRangeInBounds = offset in 0..bytes.size && length in 0..bytes.size - offset
    require(value = isRangeInBounds) {
        "Range offset=$offset, length=$length is outside an array of ${bytes.size} bytes"
    }
    val limit = offset + length
    val valueStart = skipCaptureWhitespace(
        position = offset,
        limit = limit,
        getUnit = { index -> bytes[index].toInt() and TOK.BYTE_MASK }
    )
    val valueEnd = captureJsonValueScan(
        startPosition = valueStart,
        limit = limit,
        rejectsControlCharacters = true,
        getUnit = { index -> bytes[index].toInt() and TOK.BYTE_MASK },
        onError = onError
    )
    val documentEnd = skipCaptureWhitespace(
        position = valueEnd,
        limit = limit,
        getUnit = { index -> bytes[index].toInt() and TOK.BYTE_MASK }
    )
    if (documentEnd != limit) {
        onError(EM.ERR_EXPECTED_EOF, documentEnd)
    }
    return RawJson.fromBufferSlice(
        buffer = bytes,
        offset = valueStart,
        length = valueEnd - valueStart
    )
}
