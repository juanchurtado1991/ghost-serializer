package com.ghost.serialization.types

import com.ghost.serialization.ExperimentalGhostRawJsonApi

/**
 * Object key held as the bytes between its quotes, exactly as they were written: escapes are not
 * decoded, so writing the key back gives the same bytes. Keys are equal when their bytes are, so
 * `"a"` and `"\u0061"` differ although both decode to `a`.
 *
 * @property storage Buffer that contains the key; it aliases the document the key was read from.
 * @property storageOffset Index in [storage] of the first byte after the opening quote.
 * @property storageLength Number of bytes between the quotes.
 */
@ExperimentalGhostRawJsonApi
class RawJsonKey internal constructor(
    val storage: ByteArray,
    val storageOffset: Int,
    val storageLength: Int
) {

    /** Whether [other] has the same bytes, without decoding escapes. */
    fun contentEquals(
        other: RawJsonKey?
    ): Boolean = other != null && rawContent().contentEquals(other = other.rawContent())

    /** Decodes the key to text, with its escapes resolved. */
    fun decodeToString(): String {
        val quotedKey = RawJson.fromBufferSlice(
            buffer = storage,
            offset = storageOffset - QUOTE_LENGTH,
            length = storageLength + 2 * QUOTE_LENGTH
        )
        return checkNotNull(value = quotedKey.asStringOrNull()) { "The key is not surrounded by quotes" }
    }

    override fun equals(
        other: Any?
    ): Boolean = this === other || (other is RawJsonKey && contentEquals(other = other))

    override fun hashCode(): Int = rawContent().contentHashCode()

    override fun toString(): String = "RawJsonKey(${rawContent().decodeToString()})"

    private fun rawContent(): RawJson = RawJson.fromBufferSlice(
        buffer = storage,
        offset = storageOffset,
        length = storageLength
    )

    private companion object {
        private const val QUOTE_LENGTH = 1
    }
}
