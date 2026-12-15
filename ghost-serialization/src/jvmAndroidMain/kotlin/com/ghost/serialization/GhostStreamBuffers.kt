package com.ghost.serialization

import java.io.InputStream
import java.nio.charset.Charset

/** Scratch-buffer read loop shared by the integrations that receive a body as an [InputStream] (Retrofit, Spring MVC). */
@InternalGhostApi
object GhostStreamBuffers {
    /**
     * Reads [stream] into a pooled scratch buffer of at least [initialSize] bytes that grows when full, then
     * invokes [block] with it and the filled length. The buffer goes back to the pool afterwards, so nothing
     * [block] returns may keep a view of it. A body declared in a non-UTF-8 [charset] reaches [block]
     * re-encoded as UTF-8.
     */
    inline fun <T> readToScratch(
        stream: InputStream,
        charset: Charset?,
        initialSize: Int,
        block: (buffer: ByteArray, length: Int) -> T
    ): T {
        var scratch = acquireScratchBuffer(minSize = initialSize)
        try {
            var offset = 0
            while (true) {
                if (offset == scratch.size) {
                    scratch = growScratchBuffer(scratch = scratch, usedBytes = offset)
                }

                val read = stream.read(scratch, offset, scratch.size - offset)
                if (read == -1) break
                offset += read
            }
            if (charset != null && ghostInternalNeedsTranscoding(charset = charset)) {
                val utf8 = ghostInternalTranscodeToUtf8(bytes = scratch, length = offset, charset = charset)
                return block(utf8, utf8.size)
            }
            return block(scratch, offset)
        } finally {
            releaseScratchBuffer(buffer = scratch)
        }
    }
}
