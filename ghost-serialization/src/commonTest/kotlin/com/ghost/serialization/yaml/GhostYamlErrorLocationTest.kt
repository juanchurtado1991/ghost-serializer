package com.ghost.serialization.yaml

import com.ghost.serialization.Ghost
import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.decodeFromYaml
import com.ghost.serialization.parser.yaml.GhostYamlFlatReader
import com.ghost.serialization.parser.yaml.readAllDocuments
import com.ghost.serialization.yaml.exception.GhostYamlException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Where a YAML that cannot be parsed is wrong: byte offset, line and column from 1, and the message. */
@OptIn(InternalGhostApi::class)
class GhostYamlErrorLocationTest {

    @Test
    fun columnCountsCharactersNotBytes() {
        assertLocation(
            yaml = "a: 1\nñandú 😀",
            line = 2,
            column = 8
        )
    }

    @Test
    fun everyLineBreakCountsOnce() {
        listOf("\n", "\r\n", "\r").forEach { lineBreak ->
            assertLocation(
                yaml = "a: 1${lineBreak}b: 2${lineBreak}wrong",
                line = 3,
                column = 6
            )
        }
    }

    @Test
    fun laterDocumentsCountFromTheStartOfTheInput() {
        assertLocation(
            yaml = "a: 1\n---\nb: 2\nwrong",
            line = 4,
            column = 6
        )
    }

    @Test
    fun locationSurvivesLaterDecodes() {
        val error = assertFailsWith<GhostYamlException> {
            Ghost.decodeFromYaml<IntArray>("- 1\n- *missing")
        }
        Ghost.decodeFromYaml<IntArray>("[1, 2, 3, 4, 5, 6]")

        assertEquals(
            expected = 2,
            actual = error.line
        )
    }

    @Test
    fun messageNamesLineAndColumnOnce() {
        assertEquals(
            expected = "Expected ':' after key 'wrong' (line 2, column 6)",
            actual = errorOf(yaml = "a: 1\nwrong").message
        )
    }

    @Test
    fun positionIsTheByteOffset() {
        assertEquals(
            expected = 10,
            actual = errorOf(yaml = "a: 1\nwrong").position
        )
    }

    @Test
    fun typeErrorsKeepTheirPathAndNoLocation() {
        val error = GhostYamlException(
            baseMessage = "Expected Int but found x",
            path = "$.age"
        )

        assertEquals(
            expected = "Expected Int but found x [path $.age]",
            actual = error.message
        )
        assertEquals(
            expected = listOf(-1, -1, -1),
            actual = listOf(error.position, error.line, error.column)
        )
    }

    private fun assertLocation(
        yaml: String,
        line: Int,
        column: Int
    ) {
        val error = errorOf(yaml = yaml)
        assertEquals(
            expected = line to column,
            actual = error.line to error.column,
            message = error.message
        )
    }

    private fun errorOf(
        yaml: String
    ): GhostYamlException = assertFailsWith<GhostYamlException> {
        GhostYamlFlatReader(rawData = yaml.encodeToByteArray()).readAllDocuments()
    }
}
