package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostDescription
import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization
import kotlinx.serialization.SerialName

@GhostJsonSchema
@GhostSerialization
data class ReferencesModel(
    @SerialName("user_id")
    val userId: SchemaUserId,
    val maybePriority: Priority?,
    @GhostDescription("The first \"action\"")
    val action: TicketAction,
    val maybeAction: TicketAction?,
    val flags: BooleanArray,
    val maybeCounts: IntArray? = null,
)
