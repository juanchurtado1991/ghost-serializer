package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi

/** [RawJsonTransformer] that opens every container and keeps its children, so it only removes whitespace. */
@ExperimentalGhostRawJsonApi
abstract class AbstractRawJsonTransformer : RawJsonTransformer {

    override fun shouldDescend(
        value: RawJson
    ): Boolean = true

    override fun transformElements(
        elements: List<RawJson>
    ): List<RawJson> = elements

    override fun transformMembers(
        members: List<RawJsonMember>
    ): List<RawJsonMember> = members
}
