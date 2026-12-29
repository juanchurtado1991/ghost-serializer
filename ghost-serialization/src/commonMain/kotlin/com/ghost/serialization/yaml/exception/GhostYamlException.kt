package com.ghost.serialization.yaml.exception

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.exception.hintForJsonError
import com.ghost.serialization.yaml.GhostYamlErrorMessages as EM
import com.ghost.serialization.yaml.GhostYamlScanConstants as SC
import com.ghost.serialization.yaml.GhostYamlTokens as TOK
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_ANCHOR_NOT_FOUND
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_COERCE_BOOLEANS
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_EXPECTED_LIST
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_EXPECTED_MAP
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_EXPECTED_SCALAR
import com.ghost.serialization.yaml.exception.GhostYamlHintMessages.HINT_MAX_NESTING_DEPTH

/**
 * Exception thrown when Ghost encounters invalid or unsupported YAML content.
 *
 * Cursor-phase errors (typed deserialize walking the AST) include a JSONPath-style [path]
 * (e.g. `$.user.age`). Byte-parse errors keep [path] as `"$"` — the document is not yet a
 * navigable AST, so inventing a deeper path would be misleading — and carry [position], [line]
 * and [column] instead, which are `-1` for every other error.
 *
 * [line]/[column] are computed lazily: the parser raises and discards this exception while probing
 * an anchor, so the O(N) source scan only runs if a caller actually reads them. The exception keeps
 * a reference to the input: bytes the caller overwrites before reading [line] give another line.
 * @param path JSONPath-style location for cursor-phase failures; `"$"` for parse-phase/unknown.
 * @param hint Optional developer-facing fix suggestion.
 * @property position Byte offset of what cannot be parsed, from 0.
 * @property line Line of [position], from 1 as editors count.
 * @property column Column of [position] in characters (Unicode code points), from 1.
 */
class GhostYamlException private constructor(
    private val baseMessage: String,
    val path: String,
    val hint: String?,
    val position: Int,
    private val source: ByteArray?,
) : RuntimeException() {

    private val lineCol: IntArray by lazy(mode = LazyThreadSafetyMode.NONE) {
        computeLineCol()
    }

    val column: Int get() = lineCol[1]

    val line: Int get() = lineCol[0]

    override val message: String
        get() = "$baseMessage ${formatLocation()}" +
            if (hint.isNullOrEmpty()) "" else "$HINT_PREFIX$hint"

    constructor(
        baseMessage: String,
        path: String = ROOT_PATH,
        hint: String? = null,
    ) : this(
        baseMessage = baseMessage,
        path = path,
        hint = hint,
        position = UNKNOWN_LOCATION,
        source = null,
    )

    internal constructor(
        baseMessage: String,
        hint: String?,
        position: Int,
        source: ByteArray,
    ) : this(
        baseMessage = baseMessage,
        path = ROOT_PATH,
        hint = hint,
        position = position,
        source = source,
    )

    private fun computeLineCol(): IntArray {
        val bytes = source ?: return intArrayOf(UNKNOWN_LOCATION, UNKNOWN_LOCATION)
        var columnNumber = FIRST_LINE_COLUMN
        var lineNumber = FIRST_LINE_COLUMN
        for (byteIndex in 0 until position) {
            if (endsLine(bytes = bytes, byteIndex = byteIndex)) {
                lineNumber++
                columnNumber = FIRST_LINE_COLUMN
            } else if (startsCharacter(byte = bytes[byteIndex])) {
                columnNumber++
            }
        }
        return intArrayOf(lineNumber, columnNumber)
    }

    /** `\n`, or a `\r` that no `\n` follows: a `\r\n` ends one line, not two. */
    private fun endsLine(
        bytes: ByteArray,
        byteIndex: Int
    ): Boolean = when (bytes[byteIndex]) {
        TOK.NEWLINE_BYTE -> true
        TOK.CR_BYTE -> bytes.getOrNull(index = byteIndex + 1) != TOK.NEWLINE_BYTE
        else -> false
    }

    private fun formatLocation(): String =
        if (source == null) "[path $path]" else "(line $line, column $column)"

    private fun startsCharacter(
        byte: Byte
    ): Boolean = (byte.toInt() and UTF8_LEAD_MASK) != SC.UTF8_CONT_PREFIX

    companion object {
        private const val FIRST_LINE_COLUMN = 1
        private const val HINT_PREFIX = "\nHint: "
        private const val ROOT_PATH = "$"
        private const val UNKNOWN_LOCATION = -1
        private const val UTF8_LEAD_MASK = 0xC0
    }
}

/**
 * Maps well-known YAML / shared decode error prefixes to short fix suggestions.
 * Prefers [hintForJsonError] for shared messages (required field, discriminator, enum, …),
 * then adds only YAML-specific remediation's that are clearly actionable.
 */
@InternalGhostApi
internal fun String.hintForYamlError(): String? {
    hintForJsonError()?.let { return it }

    return when {
        startsWith(prefix = EM.ERR_EXPECTED_MAP_PREFIX) -> HINT_EXPECTED_MAP

        startsWith(prefix = EM.ERR_EXPECTED_LIST_PREFIX) -> HINT_EXPECTED_LIST

        startsWith(prefix = EM.ERR_EXPECTED_INT_PREFIX) ||
            startsWith(prefix = EM.ERR_EXPECTED_LONG_PREFIX) ||
            startsWith(prefix = EM.ERR_EXPECTED_DOUBLE_PREFIX) ||
            startsWith(prefix = EM.ERR_EXPECTED_FLOAT_PREFIX) ||
            startsWith(prefix = EM.ERR_EXPECTED_ULONG_PREFIX) -> HINT_EXPECTED_SCALAR

        startsWith(prefix = EM.ERR_EXPECTED_BOOLEAN_PREFIX) -> HINT_COERCE_BOOLEANS

        startsWith(prefix = EM.ERR_MAX_NESTING_DEPTH_PREFIX) -> HINT_MAX_NESTING_DEPTH

        startsWith(prefix = EM.ERR_ANCHOR_NOT_FOUND_PREFIX) -> HINT_ANCHOR_NOT_FOUND

        else -> null
    }
}
