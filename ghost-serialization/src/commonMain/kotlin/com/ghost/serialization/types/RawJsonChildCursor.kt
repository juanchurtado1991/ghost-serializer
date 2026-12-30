package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.parser.common.json.captureJsonValueScan
import com.ghost.serialization.parser.common.json.requireCaptureUnit
import com.ghost.serialization.parser.common.json.scanCaptureKeySeparator
import com.ghost.serialization.parser.common.json.scanCaptureKeyString
import com.ghost.serialization.parser.common.json.skipCaptureWhitespace
import com.ghost.serialization.parser.common.constants.GhostJsonErrorMessages as EM
import com.ghost.serialization.parser.common.constants.GhostJsonTokens as TOK

/**
 * Calls [action] for each element of this array, in document order. Elements are slices of the same
 * buffer; nothing is copied. The array is validated as it is walked, so [action] may already have
 * run for the elements before a syntax error.
 *
 * @throws IllegalArgumentException if this value is not an array.
 * @throws GhostJsonException if the array is not valid JSON.
 */
@ExperimentalGhostRawJsonApi
inline fun RawJson.forEachElement(
    action: (RawJson) -> Unit
) {
    val cursor = elementCursor()
    var element = cursor.nextElementOrNull()
    while (element != null) {
        action(element)
        element = cursor.nextElementOrNull()
    }
}

/**
 * Calls [action] for each member of this object, in document order and including repeated keys. Keys
 * and values are slices of the same buffer; nothing is copied. The object is validated as it is
 * walked, so [action] may already have run for the members before a syntax error.
 *
 * @throws IllegalArgumentException if this value is not an object.
 * @throws GhostJsonException if the object is not valid JSON.
 */
@ExperimentalGhostRawJsonApi
inline fun RawJson.forEachMember(
    action: (key: RawJsonKey, value: RawJson) -> Unit
) {
    val cursor = memberCursor()
    var member = cursor.nextMemberOrNull()
    while (member != null) {
        action(member.key, member.value)
        member = cursor.nextMemberOrNull()
    }
}

@ExperimentalGhostRawJsonApi
@PublishedApi
internal fun RawJson.elementCursor(): RawJsonChildCursor = RawJsonChildCursor(
    raw = this,
    isObject = false
)

@ExperimentalGhostRawJsonApi
@PublishedApi
internal fun RawJson.memberCursor(): RawJsonChildCursor = RawJsonChildCursor(
    raw = this,
    isObject = true
)

@ExperimentalGhostRawJsonApi
@PublishedApi
internal class RawJsonChildCursor internal constructor(
    raw: RawJson,
    private val isObject: Boolean
) {
    private val storage: ByteArray = raw.storage
    private val sliceStart: Int = raw.storageOffset
    private val limit: Int = raw.endExclusive
    private val closing: Int = if (isObject) TOK.CLOSE_OBJ_INT else TOK.CLOSE_ARR_INT
    private var hasVisitedChild: Boolean = false
    private var position: Int = skipWhitespace(start = sliceStart)

    init {
        val opening = if (isObject) TOK.OPEN_OBJ_INT else TOK.OPEN_ARR_INT
        val isExpectedKind = position < limit && unitAt(index = position) == opening
        require(value = isExpectedKind) {
            val expectedKind = if (isObject) RawJsonKind.OBJECT else RawJsonKind.ARRAY
            "Expected a JSON $expectedKind but the value is ${raw.kind()}"
        }
        position++
    }

    fun nextElementOrNull(): RawJson? {
        if (!advanceToChild()) return null
        return readValue()
    }

    fun nextMemberOrNull(): RawJsonMember? {
        if (!advanceToChild()) return null
        val key = readKey()
        val value = readValue()
        return RawJsonMember(
            key = key,
            value = value
        )
    }

    private fun advanceToChild(): Boolean {
        position = skipWhitespace(start = position)
        val unit = requireCaptureUnit(
            position = position,
            limit = limit,
            getUnit = { index -> unitAt(index = index) },
            onError = { message, errorPosition -> throwErrorAt(message = message, errorPosition = errorPosition) }
        )
        if (unit == closing) {
            requireEndOfSlice()
            return false
        }
        if (hasVisitedChild) {
            skipComma(unit = unit)
        }
        hasVisitedChild = true
        return true
    }

    private fun readKey(): RawJsonKey {
        val keyStart = position + 1
        val afterClosingQuote = scanCaptureKeyString(
            position = position,
            limit = limit,
            rejectsControlCharacters = true,
            getUnit = { index -> unitAt(index = index) },
            onError = { message, errorPosition -> throwErrorAt(message = message, errorPosition = errorPosition) }
        )
        position = scanCaptureKeySeparator(
            position = afterClosingQuote,
            limit = limit,
            getUnit = { index -> unitAt(index = index) },
            onError = { message, errorPosition -> throwErrorAt(message = message, errorPosition = errorPosition) }
        )
        return RawJsonKey(
            storage = storage,
            storageOffset = keyStart,
            storageLength = afterClosingQuote - 1 - keyStart
        )
    }

    private fun readValue(): RawJson {
        val data = storage
        val valueStart = skipWhitespace(start = position)
        position = captureJsonValueScan(
            startPosition = valueStart,
            limit = limit,
            rejectsControlCharacters = true,
            getUnit = { index -> data[index].toInt() and TOK.BYTE_MASK },
            onError = { message, errorPosition -> throwErrorAt(message = message, errorPosition = errorPosition) }
        )
        return RawJson.fromBufferSlice(
            buffer = data,
            offset = valueStart,
            length = position - valueStart
        )
    }

    private fun requireEndOfSlice() {
        val end = skipWhitespace(start = position + 1)
        if (end != limit) {
            throwErrorAt(
                message = EM.ERR_EXPECTED_EOF,
                errorPosition = end
            )
        }
    }

    private fun skipComma(
        unit: Int
    ) {
        if (unit != TOK.COMMA_INT) {
            throwErrorAt(
                message = if (isObject) EM.ERR_EXPECTED_COMMA_OR_CLOSE_OBJ else EM.ERR_EXPECTED_COMMA_OR_CLOSE_ARR,
                errorPosition = position
            )
        }
        position = skipWhitespace(start = position + 1)
    }

    private fun skipWhitespace(
        start: Int
    ): Int = skipCaptureWhitespace(
        position = start,
        limit = limit,
        getUnit = { index -> unitAt(index = index) }
    )

    private fun throwErrorAt(
        message: String,
        errorPosition: Int
    ): Nothing = throwRawJsonError(
        storage = storage,
        sliceStart = sliceStart,
        limit = limit,
        message = message,
        position = errorPosition
    )

    private fun unitAt(
        index: Int
    ): Int = storage[index].toInt() and TOK.BYTE_MASK
}
