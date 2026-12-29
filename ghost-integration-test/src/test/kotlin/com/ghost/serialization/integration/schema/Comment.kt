package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization
data class Comment(
    val text: String,
    val replies: List<Comment> = emptyList(),
)
