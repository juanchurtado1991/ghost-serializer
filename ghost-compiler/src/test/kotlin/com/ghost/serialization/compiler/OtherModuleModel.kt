package com.ghost.serialization.compiler

import com.ghost.serialization.annotations.GhostSerialization

/** Already compiled when [GhostJsonSchemaKspTest] runs KSP, like a model that comes from another module. */
@GhostSerialization
data class OtherModuleModel(val id: Int)
