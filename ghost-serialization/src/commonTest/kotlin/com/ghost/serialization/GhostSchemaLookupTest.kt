package com.ghost.serialization

import com.ghost.serialization.contract.GhostJsonSchemaProvider
import com.ghost.serialization.contract.GhostSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** `Ghost.schema` on every target, over a serializer that offers a schema and one written before it existed. */
class GhostSchemaLookupTest {

    @Test
    fun returnsTheSchemaOfTheSerializer() {
        val serializer = object : GhostSerializer<JsonOnlyDto> by JsonOnlyDtoSerializer, GhostJsonSchemaProvider {
            override val jsonSchema: String = SCHEMA
        }

        assertEquals(
            expected = SCHEMA,
            actual = Ghost.schema(serializer = serializer)
        )
    }

    @Test
    fun serializerWithoutSchemaSaysWhatToAdd() {
        val error = assertFailsWith<IllegalArgumentException> {
            Ghost.schema(serializer = JsonOnlyDtoSerializer)
        }

        assertEquals(
            expected = "No JSON Schema generated for JsonOnlyDto. " +
                "Add @GhostJsonSchema next to @GhostSerialization on that class.",
            actual = error.message
        )
    }

    companion object {
        private const val SCHEMA = "{\"type\":\"object\"}"
    }
}
