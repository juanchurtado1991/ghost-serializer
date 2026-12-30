package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi

/**
 * Decides how [transform] and [transformTo] rebuild a document: which containers to open, and which
 * children to write and in what order. Extend [AbstractRawJsonTransformer] to override only a part.
 *
 * Containers are visited from the outside in. The children a function returns are visited next, so
 * they may be reordered, dropped, or replaced by any other valid JSON value.
 */
@ExperimentalGhostRawJsonApi
interface RawJsonTransformer {

    /** Whether to open [value], an object or an array. If not, it is written as is, whitespace included. */
    fun shouldDescend(
        value: RawJson
    ): Boolean

    /** Returns the elements to write for an array that has [elements]. */
    fun transformElements(
        elements: List<RawJson>
    ): List<RawJson>

    /** Returns the members to write for an object that has [members]. Repeated keys are not merged. */
    fun transformMembers(
        members: List<RawJsonMember>
    ): List<RawJsonMember>
}
