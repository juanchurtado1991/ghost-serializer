package com.ghost.serialization.contract

/**
 * Implemented by the generated serializer of a class annotated with `@GhostJsonSchema`. It is separate
 * from [GhostSerializer] so existing implementations of that contract stay valid.
 */
interface GhostJsonSchemaProvider {

    val jsonSchema: String
}
