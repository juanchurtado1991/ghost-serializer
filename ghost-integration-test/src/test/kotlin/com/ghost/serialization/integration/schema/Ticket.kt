package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostDescription
import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostName
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization
@GhostDescription("A support ticket read from an email")
data class Ticket(
    @GhostDescription("One sentence, in the language of the email")
    val summary: String,
    val priority: Priority,
    @GhostName("order_id")
    val orderId: String?,
    val actions: List<TicketAction>,
)
