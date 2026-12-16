@file:Suppress("NOTHING_TO_INLINE")
@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.parser.strings

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.common.GhostDiscriminatorPeeker
import com.ghost.serialization.parser.common.GhostHeuristics.initialCollectionCapacity
import com.ghost.serialization.parser.common.constants.GhostJsonErrorMessages as EM
import com.ghost.serialization.parser.common.constants.GhostJsonNumericLimits as NUM
import com.ghost.serialization.parser.common.constants.GhostJsonScanConstants as SCN
import com.ghost.serialization.parser.common.constants.GhostJsonTokens as TOK
import com.ghost.serialization.parser.common.findClosingQuoteImpl
import com.ghost.serialization.parser.common.json.JsonReaderOptions
import com.ghost.serialization.parser.common.json.beginArrayCore
import com.ghost.serialization.parser.common.json.beginObjectCore
import com.ghost.serialization.parser.common.json.computeKeyHashCore
import com.ghost.serialization.parser.common.json.consumeArraySeparatorCore
import com.ghost.serialization.parser.common.json.consumeKeySeparatorCore
import com.ghost.serialization.parser.common.json.endArrayCore
import com.ghost.serialization.parser.common.json.endObjectCore
import com.ghost.serialization.parser.common.json.handleSelectNoMatchCore
import com.ghost.serialization.parser.common.json.hasNextCore
import com.ghost.serialization.parser.common.json.nextBooleanCore
import com.ghost.serialization.parser.common.json.nextKeyCommaPreambleCore
import com.ghost.serialization.parser.common.json.nextOrNullCore
import com.ghost.serialization.parser.common.json.selectEscapedKeyCore
import com.ghost.serialization.parser.common.json.selectValidateCommasCore
import com.ghost.serialization.parser.common.json.skipValueCore
import com.ghost.serialization.parser.common.matchCoerceBooleanBytes

fun GhostJsonStringReader.beginObject() {
    beginObjectCore(
        nextNonWhitespace = { nextNonWhitespace() },
        getDepth = { depth },
        setDepth = { depth = it },
        maxDepth = maxDepth,
        getNeedsCommaMask = { needsCommaMask },
        setNeedsCommaMask = { needsCommaMask = it },
        getCommaConsumedMask = { commaConsumedMask },
        setCommaConsumedMask = { commaConsumedMask = it },
        setPredictedFieldIndex = { predictedFieldIndex = it },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.endObject() {
    endObjectCore(
        nextNonWhitespace = { nextNonWhitespace() },
        getDepth = { depth },
        setDepth = { depth = it },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.beginArray() {
    beginArrayCore(
        nextNonWhitespace = { nextNonWhitespace() },
        getDepth = { depth },
        setDepth = { depth = it },
        maxDepth = maxDepth,
        getNeedsCommaMask = { needsCommaMask },
        setNeedsCommaMask = { needsCommaMask = it },
        getCommaConsumedMask = { commaConsumedMask },
        setCommaConsumedMask = { commaConsumedMask = it },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.endArray() {
    endArrayCore(
        nextNonWhitespace = { nextNonWhitespace() },
        getDepth = { depth },
        setDepth = { depth = it },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.hasNext(): Boolean {
    val hasMore = hasNextCore(
        peekNextToken = { peekNextToken() },
        strictMode = strictMode,
        depth = depth,
        getNeedsCommaMask = { needsCommaMask },
        setNeedsCommaMask = { needsCommaMask = it },
        getCommaConsumedMask = { commaConsumedMask },
        setCommaConsumedMask = { commaConsumedMask = it },
        internalSkip = { internalSkip(it) },
        throwError = { throwError(it) },
    )
    if (hasMore) {
    }
    return hasMore
}

fun GhostJsonStringReader.nextKey(): String? {
    if (!nextKeyCommaPreambleCore(
            peekNextToken = { peekNextToken() },
            strictMode = strictMode,
            depth = depth,
            getNeedsCommaMask = { needsCommaMask },
            setNeedsCommaMask = { needsCommaMask = it },
            getCommaConsumedMask = { commaConsumedMask },
            setCommaConsumedMask = { commaConsumedMask = it },
            internalSkip = { internalSkip(it) },
            throwError = { throwError(it) },
        )
    ) {
        return null
    }
    val key = readQuotedString()
    return key
}

fun GhostJsonStringReader.consumeKeySeparator() {
    consumeKeySeparatorCore(
        nextNonWhitespace = { nextNonWhitespace() },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.consumeArraySeparator() {
    consumeArraySeparatorCore(
        strictMode = strictMode,
        depth = depth,
        getNeedsCommaMask = { needsCommaMask },
        setNeedsCommaMask = { needsCommaMask = it },
        getCommaConsumedMask = { commaConsumedMask },
        setCommaConsumedMask = { commaConsumedMask = it },
        peekNextToken = { peekNextToken() },
        internalSkip = { internalSkip(it) },
        throwError = { throwError(it) },
    )
}

fun GhostJsonStringReader.nextBoolean(): Boolean {
    val value = nextBooleanCore(
        peekNextToken = { peekNextToken() },
        skipAndValidateLiteral = { skipAndValidateLiteral(it) },
        coerceBooleans = coerceBooleans,
        internalSkip = { internalSkip(it) },
        matchCoerceBooleanBytes = { matchCoerceBooleanBytes() },
        throwError = { throwError(it) },
    )
    return value
}

fun GhostJsonStringReader.nextString(): String {
    val value = readQuotedString()
    return value
}

fun GhostJsonStringReader.nextChar(): Char {
    if (nextNonWhitespace() != TOK.QUOTE_INT) {
        throwError(EM.ERR_EXPECTED_QUOTE)
    }

    val start = position
    val end = findClosingQuote(start, limit)
    if (end != SCN.MATCH_END) {
        val length = end - start
        position = end + NUM.SINGLE_CHAR_SIZE
        nextTokenByte = SCN.RESET_TOKEN_BYTE
        when (length) {
            0 -> throwError(EM.ERR_EXPECTED_SINGLE_CHAR_STRING)
            NUM.SINGLE_CHAR_JSON_LENGTH -> {
                return rawData[start]
            }

            else -> throwError(EM.ERR_SINGLE_CHAR_STRING_WRONG_LENGTH + length)
        }
    }

    position = start - 1
    val decoded = readQuotedString()
    if (decoded.length != NUM.SINGLE_CHAR_JSON_LENGTH) {
        throwError(EM.ERR_SINGLE_CHAR_STRING_WRONG_LENGTH + decoded.length)
    }
    return decoded[0]
}

fun GhostJsonStringReader.isNextNullValue(): Boolean = peekNextToken() == TOK.NULL_CHAR_INT

fun GhostJsonStringReader.consumeNull() {
    val cursor = position
    val chars = rawChars
    val nullLength = TOK.LITERAL_NULL_LEN
    val isNotNullLiteral = cursor + nullLength > limit ||
            chars[cursor].code != TOK.NULL_CHAR_INT ||
            chars[cursor + 1].code != TOK.U_BYTE_INT ||
            chars[cursor + 2].code != TOK.L_BYTE_INT ||
            chars[cursor + 3].code != TOK.L_BYTE_INT
    if (isNotNullLiteral) {
        throwError(EM.ERR_EXPECTED_LITERAL + TOK.LITERAL_NULL)
    }
    position = cursor + nullLength
    nextTokenByte = SCN.RESET_TOKEN_BYTE
}

/** Reads a JSON string, or `null` when the next token is the `null` literal. */
fun GhostJsonStringReader.nextStringOrNull(): String? = nextOrNullCore(
    peekNextToken = { peekNextToken() },
    consumeNull = { consumeNull() },
    readValue = { nextString() },
)

/** Reads a JSON int, or `null` when the next token is the `null` literal. */
fun GhostJsonStringReader.nextIntOrNull(): Int? = nextOrNullCore(
    peekNextToken = { peekNextToken() },
    consumeNull = { consumeNull() },
    readValue = { nextInt() },
)

/** Reads a JSON long, or `null` when the next token is the `null` literal. */
fun GhostJsonStringReader.nextLongOrNull(): Long? = nextOrNullCore(
    peekNextToken = { peekNextToken() },
    consumeNull = { consumeNull() },
    readValue = { nextLong() },
)

/** Reads a JSON unsigned long, or `null` when the next token is the `null` literal. */
fun GhostJsonStringReader.nextULongOrNull(): ULong? = nextOrNullCore(
    peekNextToken = { peekNextToken() },
    consumeNull = { consumeNull() },
    readValue = { nextULong() },
)

/** Reads a JSON boolean, or `null` when the next token is the `null` literal. */
fun GhostJsonStringReader.nextBooleanOrNull(): Boolean? = nextOrNullCore(
    peekNextToken = { peekNextToken() },
    consumeNull = { consumeNull() },
    readValue = { nextBoolean() },
)

internal inline fun GhostJsonStringReader.findClosingQuote(start: Int, limit: Int): Int {
    val chars = rawChars
    return findClosingQuoteImpl(position = start, limit = limit) { chars[it].code }
}

private fun GhostJsonStringReader.matchCoerceBooleanBytes(): Boolean {
    val chars = rawChars
    val charLimit = limit
    val contentStart = position + 1
    val end = findClosingQuote(contentStart, charLimit)
    if (end == -1) throwError(EM.UNTERMINATED_STRING_ERROR)
    val length = end - contentStart
    position = end + 1
    nextTokenByte = SCN.RESET_TOKEN_BYTE
    return matchCoerceBooleanBytes(
        start = contentStart,
        length = length,
        onError = { throwError(EM.ERR_EXPECTED_BOOLEAN) },
        getByte = { chars[it].code },
    )
}

fun GhostJsonStringReader.selectNameAndConsume(options: JsonReaderOptions): Int {
    val index = internalSelect(options = options, consumeSeparator = true)
    if (index >= 0) {
    }
    return index
}

fun GhostJsonStringReader.selectString(options: JsonReaderOptions): Int =
    internalSelect(options = options, consumeSeparator = false)

private fun GhostJsonStringReader.internalSelect(
    options: JsonReaderOptions,
    consumeSeparator: Boolean
): Int {
    var token = peekNextToken()
    if (token == TOK.CLOSE_OBJ_INT) {
        return -1
    }

    token = selectValidateCommas(token = token, consumeSeparator = consumeSeparator)

    if (token != TOK.QUOTE_INT) {
        throwExpectedKeyOrStringError(consumeSeparator = consumeSeparator)
    }
    val start = position + 1
    val charLimit = limit
    val chars = rawChars

    // Optimistic in-order field match: compare the key against the predicted candidate in one
    // pass, skipping findClosingQuote + hash + verify on a hit.
    val predicted = predictedFieldIndex
    val candidates = options.rawChars
    if (predicted < candidates.size) {
        val candidate = candidates[predicted]
        val candidateLength = candidate.size
        val keyEnd = start + candidateLength
        val hasClosingQuoteAfterKey = candidateLength > 0 && keyEnd < charLimit && chars[keyEnd].code == TOK.QUOTE_INT
        if (hasClosingQuoteAfterKey) {
            // Masked-word compare for typical short field names: one or two packed-char Long
            // reads/compares beat the loop below, which for a short candidateLength never enters
            // its 4-char unrolled body at all. See ghostCharSwarLengthMasks's doc comment.
            val fitsCharFastPath = candidateLength <= SCN.MAX_CHAR_FASTPATH_LEN &&
                    start + SCN.MAX_CHAR_FASTPATH_LEN <= chars.size
            val matched = if (fitsCharFastPath) {
                val word0 = packChars4(chars = chars, index = start)
                if (candidateLength <= SCN.LONG_CHARS) {
                    (word0 and ghostCharSwarLengthMasks[candidateLength]) == options.predictedCharWord0[predicted]
                } else {
                    word0 == options.predictedCharWord0[predicted] &&
                            (packChars4(chars = chars, index = start + SCN.LONG_CHARS) and
                                    ghostCharSwarLengthMasks[candidateLength - SCN.LONG_CHARS]) ==
                            options.predictedCharWord1[predicted]
                }
            } else {
                var matchedOffset = 0
                while (matchedOffset + 3 < candidateLength &&
                    chars[start + matchedOffset] == candidate[matchedOffset] &&
                    chars[start + matchedOffset + 1] == candidate[matchedOffset + 1] &&
                    chars[start + matchedOffset + 2] == candidate[matchedOffset + 2] &&
                    chars[start + matchedOffset + 3] == candidate[matchedOffset + 3]
                ) {
                    matchedOffset += 4
                }
                while (matchedOffset < candidateLength &&
                    chars[start + matchedOffset] == candidate[matchedOffset]
                ) {
                    matchedOffset++
                }
                matchedOffset == candidateLength
            }
            if (matched) {
                predictedFieldIndex = predicted + 1
                val newPos = keyEnd + 1
                position = newPos
                nextTokenByte = SCN.RESET_TOKEN_BYTE
                if (consumeSeparator) {
                    if (newPos < charLimit && chars[newPos].code == TOK.COLON_INT) {
                        position = newPos + 1
                    } else {
                        consumeKeySeparator()
                    }
                }
                return predicted
            }
        }
    }

    val end = findClosingQuote(start, charLimit)

    if (end == -1) {
        return selectEscapedKeyCore(
            options = options,
            consumeSeparator = consumeSeparator,
            strictMode = strictMode,
            readQuotedKey = { readQuotedString() },
            consumeKeySeparator = { consumeKeySeparator() },
            throwError = { throwError(it) },
        )
    }

    val length = end - start
    val key = computeKeyHash(start = start, length = length, hasCollisions = options.hasCollisions)

    val dispatchTable = options.stringDispatch
    val hasIndex =
        ((key * options.multiplier + length) shr options.shift) and (dispatchTable.size - 1)
    val index = dispatchTable[hasIndex]

    if (index != SCN.MATCH_END) {
        if (verifyKeyMatch(
            start = start,
            length = length,
            expected = options.rawChars[index],
            consumeSeparator = consumeSeparator
        )) {
            predictedFieldIndex = index + 1
            return index
        }
    }

    if (!options.stringDispatchIsExact) {
        val candidatesByScan = options.rawChars
        for (candidateIndex in candidatesByScan.indices) {
            if (verifyKeyMatch(
                start = start,
                length = length,
                expected = candidatesByScan[candidateIndex],
                consumeSeparator = consumeSeparator
            )) {
                predictedFieldIndex = candidateIndex + 1
                return candidateIndex
            }
        }
    }

    return handleSelectNoMatch(start = start, end = end, consumeSeparator = consumeSeparator)
}

private fun GhostJsonStringReader.selectValidateCommas(token: Int, consumeSeparator: Boolean): Int =
    selectValidateCommasCore(
        token = token,
        consumeSeparator = consumeSeparator,
        strictMode = strictMode,
        depth = depth,
        getNeedsCommaMask = { needsCommaMask },
        setNeedsCommaMask = { needsCommaMask = it },
        getCommaConsumedMask = { commaConsumedMask },
        setCommaConsumedMask = { commaConsumedMask = it },
        peekNextToken = { peekNextToken() },
        internalSkip = { internalSkip(it) },
        throwError = { throwError(it) },
    )

private fun GhostJsonStringReader.handleSelectNoMatch(
    start: Int,
    end: Int,
    consumeSeparator: Boolean,
): Int =
    handleSelectNoMatchCore(
        start = start,
        end = end,
        consumeSeparator = consumeSeparator,
        strictMode = strictMode,
        limit = limit,
        getByte = { getByte(it) },
        setPosition = { position = it },
        setNextTokenByte = { nextTokenByte = it },
        consumeKeySeparator = { consumeKeySeparator() },
        decodeUnknownKey = { s, e -> rawData.substring(s, e) },
        throwError = { throwError(it) },
    )

private fun GhostJsonStringReader.throwExpectedKeyOrStringError(consumeSeparator: Boolean) {
    throwError(if (consumeSeparator) EM.ERR_EXPECTED_KEY else EM.ERR_EXPECTED_STRING)
}

private fun GhostJsonStringReader.computeKeyHash(
    start: Int,
    length: Int,
    hasCollisions: Boolean,
): Int =
    computeKeyHashCore(start = start, length = length, hasCollisions = hasCollisions) { getByte(it) }

private inline fun GhostJsonStringReader.verifyKeyMatch(
    start: Int,
    length: Int,
    expected: CharArray,
    consumeSeparator: Boolean
): Boolean {
    if (expected.size == length) {
        val chars = rawChars
        var index = 0
        while (index + 3 < length) {
            if (chars[start + index] != expected[index]) return false
            if (chars[start + index + 1] != expected[index + 1]) return false
            if (chars[start + index + 2] != expected[index + 2]) return false
            if (chars[start + index + 3] != expected[index + 3]) return false
            index += 4
        }
        while (index < length) {
            if (chars[start + index] != expected[index]) return false
            index++
        }
        val endPos = start + length
        val newPos = endPos + NUM.SINGLE_CHAR_SIZE
        position = newPos
        nextTokenByte = SCN.RESET_TOKEN_BYTE
        if (consumeSeparator) {
            if (newPos < limit) {
                val colonToken = chars[newPos].code
                if (colonToken == TOK.COLON_INT) {
                    position = newPos + NUM.SINGLE_CHAR_SIZE
                } else {
                    consumeKeySeparator()
                }
            } else {
                consumeKeySeparator()
            }
        }
        return true
    }
    return false
}

fun GhostJsonStringReader.peekStringField(name: String): String? {
    return GhostDiscriminatorPeeker.peekChars(
        chars = rawChars,
        rawData = rawData,
        start = position,
        limit = limit,
        key = name,
    )
}

fun GhostJsonStringReader.skipValue() {
    skipValueCore(
        peekNextToken = { peekNextToken() },
        beginObject = { beginObject() },
        endObject = { endObject() },
        beginArray = { beginArray() },
        endArray = { endArray() },
        hasNext = { hasNext() },
        skipQuotedString = { skipQuotedString() },
        consumeKeySeparator = { consumeKeySeparator() },
        skipValue = { skipValue() },
        skipAndValidateLiteral = { skipAndValidateLiteral(it) },
        skipNumber = { skipNumber() },
        throwError = { throwError(it) },
    )
}

inline fun <T> GhostJsonStringReader.readList(crossinline itemParser: () -> T): List<T> {
    beginArray()
    if (peekNextToken() == TOK.CLOSE_ARR_INT) {
        endArray()
        return emptyList()
    }
    val list = ArrayList<T>(initialCollectionCapacity)
    val maxSize = maxCollectionSize

    while (true) {
        list.add(itemParser())
        val next = nextNonWhitespace()
        if (next == TOK.CLOSE_ARR_INT) {
            if (depth > 0) {
                depth--
            }
            break
        }
        if (next != TOK.COMMA_INT) {
            throwError("${EM.ERR_EXPECTED_COMMA_OR_CLOSE_ARR} but found $next")
        }
        if (list.size > maxSize) {
            throwError("${EM.ERR_MAX_COLLECTION_SIZE} ($maxSize)")
        }
    }
    return list
}

inline fun <T> GhostJsonStringReader.readSet(crossinline itemParser: () -> T): Set<T> {
    beginArray()
    if (peekNextToken() == TOK.CLOSE_ARR_INT) {
        endArray()
        return emptySet()
    }
    val set = LinkedHashSet<T>(initialCollectionCapacity)
    val maxSize = maxCollectionSize

    while (true) {
        set.add(itemParser())
        val next = nextNonWhitespace()
        if (next == TOK.CLOSE_ARR_INT) {
            if (depth > 0) {
                depth--
            }
            break
        }
        if (next != TOK.COMMA_INT) {
            throwError("${EM.ERR_EXPECTED_COMMA_OR_CLOSE_ARR} but found $next")
        }
        if (set.size > maxSize) {
            throwError("${EM.ERR_MAX_COLLECTION_SIZE} ($maxSize)")
        }
    }
    return set
}

inline fun <K, V> GhostJsonStringReader.readMap(
    crossinline keyParser: () -> K?,
    crossinline valueParser: () -> V
): Map<K, V> {
    beginObject()
    if (peekNextToken() == TOK.CLOSE_OBJ_INT) {
        endObject()
        return emptyMap()
    }

    val map = LinkedHashMap<K, V>(initialCollectionCapacity)
    val maxSize = maxCollectionSize

    while (true) {
        val key = keyParser() ?: throwError(EM.ERR_TRAILING_COMMA)
        consumeKeySeparator()
        val value = valueParser()
        map[key] = value

        val next = nextNonWhitespace()
        if (next == TOK.CLOSE_OBJ_INT) {
            if (depth > 0) {
                depth--
            }
            break
        }
        if (next != TOK.COMMA_INT) {
            throwError("${EM.ERR_EXPECTED_COMMA_OR_CLOSE_OBJ} but found $next")
        }
        if (depth < SCN.MAX_BITMASK_DEPTH) {
            val bit = SCN.BITMASK_UNIT shl depth
            commaConsumedMask = commaConsumedMask and bit.inv()
            needsCommaMask = needsCommaMask or bit
        }
        if (map.size > maxSize) {
            throwError("${EM.ERR_MAX_COLLECTION_SIZE} ($maxSize)")
        }
    }
    return map
}
