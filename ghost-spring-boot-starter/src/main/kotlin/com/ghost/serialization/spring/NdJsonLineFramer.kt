package com.ghost.serialization.spring

/**
 * Splits an NDJSON byte stream into its non-empty lines, whatever the size of the chunks it arrives in. Only new
 * bytes are scanned, and the unfinished line grows by doubling, so a record split into many chunks costs linear time.
 * One instance serves one subscription; Reactor delivers its chunks one at a time.
 */
internal class NdJsonLineFramer {

    private var pending = EMPTY
    private var pendingSize = 0

    /** Adds [chunk] and returns the lines it completes, without their line break. */
    fun addChunk(
        chunk: ByteArray
    ): List<ByteArray> {
        val lines = mutableListOf<ByteArray>()
        var lineStart = 0
        for (index in chunk.indices) {
            if (chunk[index] == GhostSpringMediaTypes.NDJSON_NEWLINE) {
                val line = completeLine(
                    chunk = chunk,
                    from = lineStart,
                    to = index
                )
                if (line.isNotEmpty()) lines += line
                lineStart = index + 1
            }
        }
        appendPending(
            chunk = chunk,
            from = lineStart
        )
        return lines
    }

    /** Returns the last line when the stream ends without a line break, or an empty array if there is none. */
    fun takeRemainder(): ByteArray = completeLine(
        chunk = EMPTY,
        from = 0,
        to = 0
    )

    private fun appendPending(
        chunk: ByteArray,
        from: Int
    ) {
        val added = chunk.size - from
        if (added == 0) return
        val needed = pendingSize + added
        if (needed > pending.size) {
            pending = pending.copyOf(newSize = maxOf(a = needed, b = pending.size * GROWTH_FACTOR))
        }
        chunk.copyInto(
            destination = pending,
            destinationOffset = pendingSize,
            startIndex = from
        )
        pendingSize = needed
    }

    private fun completeLine(
        chunk: ByteArray,
        from: Int,
        to: Int
    ): ByteArray {
        if (pendingSize == 0) return chunk.copyOfRange(fromIndex = from, toIndex = to)
        val line = pending.copyOf(newSize = pendingSize + to - from)
        chunk.copyInto(
            destination = line,
            destinationOffset = pendingSize,
            startIndex = from,
            endIndex = to
        )
        pending = EMPTY
        pendingSize = 0
        return line
    }

    private companion object {
        val EMPTY = ByteArray(size = 0)
        const val GROWTH_FACTOR = 2
    }
}
