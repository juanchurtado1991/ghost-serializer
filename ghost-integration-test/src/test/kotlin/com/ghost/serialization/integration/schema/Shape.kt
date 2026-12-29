package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostDescription
import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization(discriminator = "kind")
sealed interface Shape {
    @GhostDescription("A circle by its radius")
    @GhostSerialization(name = "circle")
    data class Circle(val radius: Double) : Shape

    @GhostSerialization
    data object Unknown : Shape
}
