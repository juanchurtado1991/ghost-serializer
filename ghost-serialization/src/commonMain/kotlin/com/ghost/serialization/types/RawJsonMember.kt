package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi

/**
 * One member of a JSON object. Members are equal when the bytes of both the key and the value are.
 *
 * @property key The key as written, with its escapes.
 * @property value The value as written.
 */
@ExperimentalGhostRawJsonApi
class RawJsonMember(
    val key: RawJsonKey,
    val value: RawJson
) {

    override fun equals(
        other: Any?
    ): Boolean = this === other || (other is RawJsonMember && key == other.key && value == other.value)

    override fun hashCode(): Int = HASH_MULTIPLIER * key.hashCode() + value.hashCode()

    override fun toString(): String = "RawJsonMember(key=$key, value=$value)"

    private companion object {
        private const val HASH_MULTIPLIER = 31
    }
}
