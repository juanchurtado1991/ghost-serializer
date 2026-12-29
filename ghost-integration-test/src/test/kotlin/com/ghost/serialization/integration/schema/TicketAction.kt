package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostSerialization

@GhostSerialization
sealed class TicketAction {
    @GhostSerialization
    data class Refund(val amount: Double) : TicketAction()

    @GhostSerialization
    data class Reply(val text: String) : TicketAction()
}
