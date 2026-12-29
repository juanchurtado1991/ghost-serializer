package com.ghost.serialization.integration.schema

import com.ghost.serialization.Ghost
import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.integration.model.Address
import io.github.optimumcode.json.schema.JsonSchema
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Whole schemas as text, and their honesty: what Ghost writes validates, and for every variant of it with a key
 * removed or a value changed, Ghost reads whatever the schema accepts. A removed key or a `null` must also be
 * refused by both.
 */
class GhostJsonSchemaTest {

    @Test
    fun arraysReferencesAndNullableTypes() {
        assertEquals(
            expected = REFERENCES_SCHEMA,
            actual = Ghost.schema<ReferencesModel>()
        )
        assertHonest(
            value = ReferencesModel(
                userId = SchemaUserId(value = 1),
                maybePriority = Priority.LOW,
                action = TicketAction.Refund(amount = 2.5),
                maybeAction = TicketAction.Reply(text = "hi"),
                flags = booleanArrayOf(true),
                maybeCounts = intArrayOf(1, 2)
            )
        )
        assertHonest(
            value = ReferencesModel(
                userId = SchemaUserId(value = 1),
                maybePriority = null,
                action = TicketAction.Reply(text = "hi"),
                maybeAction = null,
                flags = booleanArrayOf()
            )
        )
    }

    @Test
    fun classWithoutTheAnnotationSaysWhatToAdd() {
        val error = assertFailsWith<IllegalArgumentException> { Ghost.schema<Address>() }

        assertContains(
            charSequence = error.message.orEmpty(),
            other = "No JSON Schema generated for Address. Add @GhostJsonSchema"
        )
    }

    @Test
    fun collections() {
        assertEquals(
            expected = COLLECTIONS_SCHEMA,
            actual = Ghost.schema<CollectionsModel>()
        )
        assertHonest(
            value = CollectionsModel(
                names = listOf("a"),
                unique = setOf(1, 2),
                scores = mapOf("x" to 1.5),
                holes = listOf(1, null),
                nested = mapOf("ids" to listOf(SchemaUserId(value = 3))),
                priorities = listOf(Priority.LOW, Priority.URGENT),
                maybeNames = listOf("b")
            )
        )
    }

    @Test
    fun documentedExampleFromSchemaToReply() {
        val format = """{"type":"json_schema","schema":${Ghost.schema<Ticket>()}}"""
        val reply = """{"summary":"Broken cup","priority":"urgent","actions":[{"type":"Refund","amount":12.5}]}"""

        val ticket = Ghost.deserialize<Ticket>(json = reply)

        assertTrue(actual = Json.parseToJsonElement(string = format) is JsonObject)
        assertTrue(
            actual = JsonSchema.fromDefinition(schema = Ghost.schema<Ticket>())
                .accepts(element = Json.parseToJsonElement(string = reply))
        )
        assertEquals(
            expected = Ticket(
                summary = "Broken cup",
                priority = Priority.URGENT,
                orderId = null,
                actions = listOf(TicketAction.Refund(amount = 12.5))
            ),
            actual = ticket
        )
    }

    @Test
    fun flatClass() {
        assertEquals(
            expected = FLAT_SCHEMA,
            actual = Ghost.schema<FlatModel>()
        )
        assertHonest(
            value = FlatModel(
                text = "a",
                int = Int.MIN_VALUE,
                long = Long.MAX_VALUE,
                short = Short.MIN_VALUE,
                byte = Byte.MAX_VALUE,
                double = 1e-7,
                float = 1.5f,
                boolean = true,
                unsignedInt = UInt.MAX_VALUE,
                unsignedLong = 5uL, // The validator, not Ghost, fails on a number above Long.MAX_VALUE.
                unsignedShort = UShort.MAX_VALUE,
                unsignedByte = UByte.MAX_VALUE,
                maybeInt = null,
                maybeWithDefault = "b"
            )
        )
    }

    @Test
    fun nestedClassesWithEnumAndNullable() {
        assertEquals(
            expected = TICKET_SCHEMA,
            actual = Ghost.schema<Ticket>()
        )
        assertHonest(
            value = Ticket(
                summary = "Broken cup",
                priority = Priority.URGENT,
                orderId = "A-1",
                actions = listOf(TicketAction.Refund(amount = 12.5), TicketAction.Reply(text = "Sorry"))
            )
        )
    }

    @Test
    fun recursiveClassReferencesItsDefinition() {
        assertEquals(
            expected = COMMENT_SCHEMA,
            actual = Ghost.schema<Comment>()
        )
        assertHonest(
            value = Comment(
                text = "a",
                replies = listOf(Comment(text = "b", replies = listOf(Comment(text = "c"))))
            )
        )
    }

    @Test
    fun sealedClassWithItsDiscriminator() {
        assertEquals(
            expected = SHAPE_SCHEMA,
            actual = Ghost.schema<Shape>()
        )
        assertHonest<Shape>(value = Shape.Circle(radius = 2.0))
        assertHonest<Shape>(value = Shape.Unknown)
    }

    @Test
    fun subclassDeclaredBeforeItsSealedParentHasItsOwnSchema() {
        assertEquals(
            expected = CAR_SCHEMA,
            actual = Ghost.schema<Car>()
        )
        assertEquals(
            expected = Car(doors = 4),
            actual = Ghost.deserialize<Car>(json = """{"doors":4}""")
        )
        assertHonest<Vehicle>(value = Truck(load = 2))
    }

    @Test
    fun subclassOfASealedParentNamedByATypealiasHasItsDiscriminator() {
        assertEquals(
            expected = """{"type":"Bike","gears":3}""",
            actual = Ghost.encodeToString<Vehicle>(value = Bike(gears = 3))
        )
        assertHonest<Vehicle>(value = Bike(gears = 3))
    }

    private inline fun <reified T : Any> assertHonest(
        value: T
    ) {
        val schema = JsonSchema.fromDefinition(schema = Ghost.schema<T>())
        val written = Json.parseToJsonElement(string = Ghost.encodeToString(value = value))
        val reads = { element: JsonElement -> isReadable<T>(json = element.toString()) }

        assertTrue(
            actual = schema.accepts(element = written) && reads(written),
            message = written.toString()
        )
        absences(element = written).forEach { variant ->
            assertEquals(
                expected = reads(variant),
                actual = schema.accepts(element = variant),
                message = variant.toString()
            )
        }
        replacements(
            element = written,
            values = WRONG_VALUES
        ).filter { schema.accepts(element = it) }.forEach { variant ->
            assertTrue(
                actual = reads(variant),
                message = variant.toString()
            )
        }
    }

    private inline fun <reified T : Any> isReadable(
        json: String
    ): Boolean = try {
        Ghost.deserialize<T>(json = json)
        true
    } catch (_: GhostJsonException) {
        false
    }

    companion object {
        private val CAR_SCHEMA = """
            {
                "type":"object",
                "properties":{"type":{"type":"string","enum":["Car"]},"doors":{"type":"integer"}},
                "required":["type","doors"],
                "additionalProperties":false
            }
        """.compact()
        private val COLLECTIONS_SCHEMA = $$"""
            {
                "type":"object",
                "properties":{
                    "names":{"type":"array","items":{"type":"string"}},
                    "unique":{"type":"array","items":{"type":"integer"}},
                    "scores":{"type":"object","additionalProperties":{"type":"number"}},
                    "holes":{"type":"array","items":{"type":["integer","null"]}},
                    "nested":{
                        "type":"object",
                        "additionalProperties":{"type":"array","items":{"description":"Id of a user","type":"integer"}}
                    },
                    "priorities":{"type":"array","items":{"type":"string","enum":["low","urgent"]}},
                    "maybeNames":{"type":["array","null"],"items":{"type":"string"}}
                },
                "required":["names","unique","scores","holes","nested","priorities"],
                "additionalProperties":false
            }
        """.compact()
        private val COMMENT_SCHEMA = $$"""
            {
                "type":"object",
                "properties":{
                    "text":{"type":"string"},
                    "replies":{"type":"array","items":{"$ref":"#/$defs/Comment"}}
                },
                "required":["text"],
                "additionalProperties":false,
                "$defs":{
                    "Comment":{
                        "type":"object",
                        "properties":{
                            "text":{"type":"string"},
                            "replies":{"type":"array","items":{"$ref":"#/$defs/Comment"}}
                        },
                        "required":["text"],
                        "additionalProperties":false
                    }
                }
            }
        """.compact()
        private val FLAT_SCHEMA = $$"""
            {
                "type":"object",
                "properties":{
                    "text":{"type":"string"},
                    "int":{"type":"integer"},
                    "long":{"type":"integer"},
                    "short":{"type":"integer"},
                    "byte":{"type":"integer"},
                    "double":{"type":"number"},
                    "float":{"type":"number"},
                    "boolean":{"type":"boolean"},
                    "unsignedInt":{"type":"integer"},
                    "unsignedLong":{"type":"integer"},
                    "unsignedShort":{"type":"integer"},
                    "unsignedByte":{"type":"integer"},
                    "maybeInt":{"type":["integer","null"]},
                    "withDefault":{"type":"integer"},
                    "maybeWithDefault":{"type":["string","null"]}
                },
                "required":[
                    "text",
                    "int",
                    "long",
                    "short",
                    "byte",
                    "double",
                    "float",
                    "boolean",
                    "unsignedInt",
                    "unsignedLong",
                    "unsignedShort",
                    "unsignedByte"
                ],
                "additionalProperties":false
            }
        """.compact()
        private val REFERENCES_SCHEMA = $$"""
            {
                "type":"object",
                "properties":{
                    "user_id":{"description":"Id of a user","type":"integer"},
                    "maybePriority":{"anyOf":[{"type":"string","enum":["low","urgent"]},{"type":"null"}]},
                    "action":{"description":"The first \"action\"","anyOf":[{"$ref":"#/$defs/TicketAction"}]},
                    "maybeAction":{"anyOf":[{"$ref":"#/$defs/TicketAction"},{"type":"null"}]},
                    "flags":{"type":"array","items":{"type":"boolean"}},
                    "maybeCounts":{"type":["array","null"],"items":{"type":"integer"}}
                },
                "required":["user_id","action","flags"],
                "additionalProperties":false,
                "$defs":{
                    "TicketAction":{
                        "anyOf":[
                            {"$ref":"#/$defs/TicketAction_Refund"},
                            {"$ref":"#/$defs/TicketAction_Reply"}
                        ]
                    },
                    "TicketAction_Refund":{
                        "type":"object",
                        "properties":{"type":{"type":"string","enum":["Refund"]},"amount":{"type":"number"}},
                        "required":["type","amount"],
                        "additionalProperties":false
                    },
                    "TicketAction_Reply":{
                        "type":"object",
                        "properties":{"type":{"type":"string","enum":["Reply"]},"text":{"type":"string"}},
                        "required":["type","text"],
                        "additionalProperties":false
                    }
                }
            }
        """.compact()
        private val SHAPE_SCHEMA = $$"""
            {
                "anyOf":[{"$ref":"#/$defs/Shape_Circle"},{"$ref":"#/$defs/Shape_Unknown"}],
                "$defs":{
                    "Shape_Circle":{
                        "description":"A circle by its radius",
                        "type":"object",
                        "properties":{"kind":{"type":"string","enum":["circle"]},"radius":{"type":"number"}},
                        "required":["kind","radius"],
                        "additionalProperties":false
                    },
                    "Shape_Unknown":{
                        "type":"object",
                        "properties":{"kind":{"type":"string","enum":["Unknown"]}},
                        "required":["kind"],
                        "additionalProperties":false
                    }
                }
            }
        """.compact()
        private val TICKET_SCHEMA = $$"""
            {
                "description":"A support ticket read from an email",
                "type":"object",
                "properties":{
                    "summary":{"description":"One sentence, in the language of the email","type":"string"},
                    "priority":{"type":"string","enum":["low","urgent"]},
                    "order_id":{"type":["string","null"]},
                    "actions":{"type":"array","items":{"$ref":"#/$defs/TicketAction"}}
                },
                "required":["summary","priority","actions"],
                "additionalProperties":false,
                "$defs":{
                    "TicketAction":{
                        "anyOf":[
                            {"$ref":"#/$defs/TicketAction_Refund"},
                            {"$ref":"#/$defs/TicketAction_Reply"}
                        ]
                    },
                    "TicketAction_Refund":{
                        "type":"object",
                        "properties":{"type":{"type":"string","enum":["Refund"]},"amount":{"type":"number"}},
                        "required":["type","amount"],
                        "additionalProperties":false
                    },
                    "TicketAction_Reply":{
                        "type":"object",
                        "properties":{"type":{"type":"string","enum":["Reply"]},"text":{"type":"string"}},
                        "required":["type","text"],
                        "additionalProperties":false
                    }
                }
            }
        """.compact()
        private val WRONG_VALUES = listOf(
            JsonPrimitive(value = "text"),
            JsonPrimitive(value = 1),
            JsonPrimitive(value = 1.5),
            JsonPrimitive(value = true),
            JsonArray(content = emptyList()),
            JsonObject(content = emptyMap())
        )

        /** Every variant of [element] with one key removed or one value set to `null`, at any depth. */
        private fun absences(
            element: JsonElement
        ): List<JsonElement> = removals(element = element) + replacements(
            element = element,
            values = listOf(JsonNull)
        )

        private fun JsonSchema.accepts(
            element: JsonElement
        ): Boolean = validate(element) { }

        /** The schemas are laid out in lines to be read; Ghost writes them in one. */
        private fun String.compact(): String = lines().joinToString(separator = "") { it.trim() }

        private fun mapEach(
            element: JsonElement,
            variants: (JsonElement) -> List<JsonElement>
        ): List<JsonElement> = when (element) {
            is JsonObject -> element.flatMap { (key, member) ->
                variants(member).map { JsonObject(content = element + (key to it)) }
            }

            is JsonArray -> element.flatMapIndexed { index, item ->
                variants(item).map { variant ->
                    JsonArray(content = element.mapIndexed { at, other -> if (at == index) variant else other })
                }
            }

            else -> emptyList()
        }

        private fun removals(
            element: JsonElement
        ): List<JsonElement> {
            val here = (element as? JsonObject)?.keys.orEmpty().map { JsonObject(content = element as JsonObject - it) }
            return here + mapEach(element = element) { removals(element = it) }
        }

        private fun replacements(
            element: JsonElement,
            values: List<JsonElement>
        ): List<JsonElement> = mapEach(element = element) { member ->
            values + replacements(
                element = member,
                values = values
            )
        }
    }
}
