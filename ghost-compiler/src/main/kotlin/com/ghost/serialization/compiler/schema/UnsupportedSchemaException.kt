package com.ghost.serialization.compiler.schema

/** Carries why a type has no truthful schema up to the property (or root class) the error must name. */
internal class UnsupportedSchemaException(reason: String) : Exception(reason)
