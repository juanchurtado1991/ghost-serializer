package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization
data class CollectionsModel(
    val names: List<String>,
    val unique: Set<Int>,
    val scores: Map<String, Double>,
    val holes: List<Int?>,
    val nested: Map<String, List<SchemaUserId>>,
    val priorities: List<Priority>,
    val maybeNames: List<String>? = null,
)
