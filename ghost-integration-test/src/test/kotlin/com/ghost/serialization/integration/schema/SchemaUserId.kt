package com.ghost.serialization.integration.schema

import com.ghost.serialization.annotations.GhostDescription

@GhostDescription("Id of a user")
@JvmInline
value class SchemaUserId(val value: Long)
