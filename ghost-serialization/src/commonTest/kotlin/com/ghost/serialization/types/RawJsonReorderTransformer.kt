@file:OptIn(ExperimentalGhostRawJsonApi::class)

package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi

internal class RawJsonReorderTransformer(
    private val k: Long
) : AbstractRawJsonTransformer() {

    override fun transformElements(
        elements: List<RawJson>
    ): List<RawJson> {
        val size = elements.size
        if (size < 2) return elements
        val shift = k.mod(other = size)
        return List(size = size) { index -> elements[size - 1 - (index - shift).mod(other = size)] }
    }
}
