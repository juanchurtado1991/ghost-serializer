@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization.yaml

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.parser.yaml.GhostYamlFlatReader
import com.ghost.serialization.parser.yaml.readDocument
import com.ghost.serialization.parser.yaml.skipWhitespaceAndComments
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * A flow collection computes the indentation of its line at every element. Walking back to the start of the line
 * each time made a long line quadratic; the reader now remembers the line it measured last.
 */
class GhostYamlLongLineTest {

    @Test
    fun indentMatchesAFullScanFromAnyPosition() {
        val random = Random(seed = SEED)
        repeat(times = DOCUMENTS) {
            val bytes = ByteArray(size = DOCUMENT_SIZE) { ALPHABET[random.nextInt(until = ALPHABET.length)].code.toByte() }
            val reader = GhostYamlFlatReader(rawData = bytes)
            repeat(times = JUMPS) {
                reader.position = random.nextInt(until = DOCUMENT_SIZE + 1)
                reader.skipWhitespaceAndComments()
                assertIndentMatchesFullScan(reader = reader, bytes = bytes)
            }
        }
    }

    @Test
    fun indentIsMeasuredAgainWhenThePayloadIsReplaced() {
        val reader = GhostYamlFlatReader(rawData = "      a, b".encodeToByteArray())
        reader.skipWhitespaceAndComments()
        val replacement = "\n  a, b".encodeToByteArray()
        reader.rawData = replacement
        reader.position = 0
        reader.limit = replacement.size
        reader.skipWhitespaceAndComments()
        assertEquals(expected = 2, actual = reader.currentIndent)
    }

    @Test
    fun longFlowMappingParsesInLinearTime() {
        val parsed = parseWithinLimit(yaml = (1..ELEMENTS).joinToString(prefix = "{", postfix = "}") { "k$it: $it" })
        assertEquals(expected = ELEMENTS, actual = (parsed as Map<*, *>).size)
    }

    @Test
    fun longFlowSequenceParsesInLinearTime() {
        val parsed = parseWithinLimit(yaml = (1..ELEMENTS).joinToString(prefix = "[", postfix = "]"))
        assertEquals(expected = (1L..ELEMENTS).toList(), actual = parsed)
    }

    private fun assertIndentMatchesFullScan(
        reader: GhostYamlFlatReader,
        bytes: ByteArray
    ) {
        val text = bytes.decodeToString()
        val lineStart = text.substring(startIndex = 0, endIndex = reader.position).indexOfLast { it == '\n' || it == '\r' } + 1
        val line = text.substring(startIndex = lineStart)
        val spaces = line.takeWhile { it == ' ' }.length
        assertEquals(expected = spaces, actual = reader.currentIndent)
        assertEquals(expected = line.getOrNull(index = spaces) == '\t', actual = reader.indentHasTab)
    }

    private fun parseWithinLimit(
        yaml: String
    ): Any? {
        val (parsed, elapsed) = measureTimedValue {
            GhostYamlFlatReader(rawData = yaml.encodeToByteArray()).readDocument()
        }
        assertTrue(actual = elapsed < TIME_LIMIT, message = "Took $elapsed")
        return parsed
    }

    private companion object {
        const val ALPHABET = "a, \t\n\r  "
        const val DOCUMENTS = 300
        const val DOCUMENT_SIZE = 60
        const val ELEMENTS = 60_000
        const val JUMPS = 60
        const val SEED = 7
        val TIME_LIMIT = 3.seconds
    }
}
