package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostName
import com.ghost.serialization.annotations.GhostSerialization

@GhostSerialization
enum class Priority {
    @GhostName("low")
    LOW,

    @GhostName("urgent")
    URGENT
}
