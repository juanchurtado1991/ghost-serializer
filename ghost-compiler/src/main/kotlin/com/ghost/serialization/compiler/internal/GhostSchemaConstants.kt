package com.ghost.serialization.compiler.internal

/** JSON Schema generation: the annotation and runtime names it uses, the schema vocabulary, and the reasons a
 * class or property has no schema. */
internal object GhostSchemaConstants {

    const val ANNOTATION_JSON_SCHEMA = "GhostJsonSchema"
    const val ANNOTATION_JSON_SCHEMA_QUALIFIED = "com.ghost.serialization.annotations.GhostJsonSchema"
    const val PROVIDER_INTERFACE = "GhostJsonSchemaProvider"
    const val PROVIDER_PROPERTY = "jsonSchema"

    const val KEY_ADDITIONAL_PROPERTIES = "additionalProperties"
    const val KEY_ANY_OF = "anyOf"
    const val KEY_DEFINITIONS = "\$defs"
    const val KEY_DESCRIPTION = "description"
    const val KEY_ENUM = "enum"
    const val KEY_ITEMS = "items"
    const val KEY_PROPERTIES = "properties"
    const val KEY_REFERENCE = "\$ref"
    const val KEY_REQUIRED = "required"
    const val KEY_TYPE = "type"
    const val REFERENCE_PREFIX = "#/\$defs/"

    const val TYPE_ARRAY = "array"
    const val TYPE_BOOLEAN = "boolean"
    const val TYPE_INTEGER = "integer"
    const val TYPE_NULL = "null"
    const val TYPE_NUMBER = "number"
    const val TYPE_OBJECT = "object"
    const val TYPE_STRING = "string"

    const val ERR_ORPHAN = "GhostJsonSchema: @GhostJsonSchema requires @GhostSerialization on the same class."
    const val ERR_UNSUPPORTED = "GhostJsonSchema: '%s' has no JSON Schema: %s"
    const val REASON_BODY_PROPERTY =
        "it is declared in the class body, so Ghost writes it but never reads it. " +
            "Move it to the constructor or add @GhostIgnore."
    const val REASON_BYTE_ARRAY = "a ByteArray holds raw JSON of any shape. Use a @GhostSerialization class."
    const val REASON_CHAR =
        "a Char is a string of exactly one character, a limit the schema does not express. Use String."
    const val REASON_CUSTOM_CODER = "@GhostDecoder/@GhostEncoder decide its JSON in code Ghost cannot describe."
    const val REASON_DISCRIMINATOR_PROPERTY =
        "it has the same name as the discriminator of its sealed class. Remove it: Ghost writes the discriminator."
    const val REASON_DISCRIMINATORS =
        "'%s' has another sealed parent, whose discriminator is the one Ghost writes. Use the same one in both."
    const val REASON_INFERRED = "'%s' uses inferred = true, which has no discriminator to describe."
    const val REASON_MAP_KEY = "a Map key must be a String."
    const val REASON_OTHER_MODULE =
        "'%s' is declared in another module, where names set with @GhostName are not visible to KSP."
    const val REASON_PROTO = "'%s' uses @GhostProtoSerialization, whose proto3 JSON mapping is not described."
    const val REASON_RAW_JSON = "a RawJson holds JSON of any shape. Use a @GhostSerialization class."
    const val REASON_SEALED_SUBCLASS =
        "'%s' is a sealed, value or enum subclass, and Ghost writes no discriminator for those."
    const val REASON_STRUCTURAL = "@GhostFlatten/@GhostWrap/@GhostWrappedKeys are not described."
    const val REASON_TYPEALIAS = "'%s' is a typealias, which the schema does not follow. Use the type it names, or List, Set or Map."
    const val REASON_UNKNOWN_TYPE = "Ghost generates no serializer for the type '%s', so its JSON is unknown."
}
