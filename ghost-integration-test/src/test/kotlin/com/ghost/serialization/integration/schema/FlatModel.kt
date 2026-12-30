package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization
data class FlatModel(
    val text: String,
    val int: Int,
    val long: Long,
    val short: Short,
    val byte: Byte,
    val double: Double,
    val float: Float,
    val boolean: Boolean,
    val unsignedInt: UInt,
    val unsignedLong: ULong,
    val unsignedShort: UShort,
    val unsignedByte: UByte,
    val maybeInt: Int?,
    val withDefault: Int = 7,
    val maybeWithDefault: String? = null,
)
