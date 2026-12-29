package com.ghost.serialization.annotations

/**
 * Opt-in marker that generates the JSON Schema of a class already annotated with
 * [GhostSerialization], read at runtime with `Ghost.schema<T>()`.
 *
 * Only the root class needs it: the classes and enums it uses are described inside its schema.
 * A property the schema cannot describe truthfully ([GhostDecoder], [GhostFlatten], `RawJson`, …)
 * is a KSP error.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class GhostJsonSchema
