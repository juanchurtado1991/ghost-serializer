package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostSerialization

typealias AnyVehicle = Vehicle

@GhostSerialization
data class Bike(val gears: Int) : AnyVehicle

// The subclasses stay above their parent: KSP visits them first, and the parent must not take their place.
@GhostJsonSchema
@GhostSerialization
data class Car(val doors: Int) : Vehicle

@GhostJsonSchema
@GhostSerialization
data class Truck(val load: Int) : Vehicle

@GhostJsonSchema
@GhostSerialization
sealed interface Vehicle
