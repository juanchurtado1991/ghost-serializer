package com.ghost.serialization.integration

import com.ghost.serialization.Ghost
import com.ghost.serialization.integration.model.MapEdgeCaseModel
import com.ghost.serialization.integration.model.NestedGenericModel
import okio.Buffer
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** A `Map` inside a class keeps the order of the document, so encoding it again gives the same text. */
class GhostMapFieldOrderTest {

    @Test
    fun mapFieldIsWrittenBackInTheSameOrder() {
        val json = KEYS.joinToString(separator = ",", prefix = "{\"complexKeys\":{", postfix = "}}") { "\"$it\":\"v\"" }
        val fromString = Ghost.deserialize<MapEdgeCaseModel>(json)
        val fromBytes = Ghost.deserialize<MapEdgeCaseModel>(json.encodeToByteArray())
        val fromStream = Ghost.deserializeStreaming<MapEdgeCaseModel>(Buffer().writeUtf8(string = json))
        for (decoded in listOf(fromString, fromBytes, fromStream)) {
            assertEquals(expected = KEYS, actual = decoded.complexKeys.keys.toList())
            assertEquals(expected = json, actual = Ghost.encodeToString(value = decoded))
        }
    }

    @Test
    fun nestedMapsAreWrittenBackInTheSameOrder() {
        val inner = KEYS.joinToString(separator = ",", prefix = "{", postfix = "}") { "\"$it\":1" }
        val json = KEYS.joinToString(separator = ",", prefix = "{\"data\":{", postfix = "}}") { "\"$it\":[$inner]" }
        val decoded = Ghost.deserialize<NestedGenericModel>(json)
        assertEquals(expected = json, actual = Ghost.encodeToString(value = decoded))
    }

    private companion object {
        val KEYS = listOf("zeta", "alpha", "mike", "bravo", "yankee", "charlie")
    }
}
