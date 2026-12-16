package com.ghost.serialization.spring

import com.ghost.serialization.exception.GhostJsonException
import com.ghost.serialization.spring.fixture.HelloMessage
import io.netty.buffer.UnpooledByteBufAllocator
import org.junit.jupiter.api.Test
import org.springframework.core.ResolvableType
import org.springframework.core.io.buffer.DataBuffer
import org.springframework.core.io.buffer.NettyDataBuffer
import org.springframework.core.io.buffer.NettyDataBufferFactory
import reactor.core.publisher.Flux
import reactor.test.StepVerifier
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * NDJSON records reach [GhostReactiveDecoder] in chunks of any size. Whatever the size, every record must decode,
 * in time proportional to the input, and every buffer must be released.
 */
class GhostNdJsonDecodingTest {

    private val decoder = GhostReactiveDecoder()
    private val bufferFactory = NettyDataBufferFactory(UnpooledByteBufAllocator(false))
    private val messages = listOf(
        HelloMessage(id = 1, name = "a"),
        HelloMessage(id = 2, name = "ñandú €5 😀"),
        HelloMessage(id = 3, name = "日本語")
    )

    @Test
    fun decodesAnyChunkSizeWithBlankLines() {
        val body = messages.joinToString(separator = "\n\n", prefix = "\n", postfix = "\n\n") { lineOf(message = it) }
        assertDecodesWithAnyChunkSize(body = body)
    }

    @Test
    fun decodesAnyChunkSizeWithoutAFinalLineBreak() {
        assertDecodesWithAnyChunkSize(body = messages.joinToString(separator = "\n") { lineOf(message = it) })
    }

    @Test
    fun emptyAndBlankBodiesHaveNoRecords() {
        for (body in listOf("", "\n", "\n\n\n")) {
            assertEquals(expected = emptyList(), actual = decodeAll(buffers = chunksOf(body = body, size = 1)))
        }
    }

    @Test
    fun largeRecordInSmallChunksDecodesInLinearTime() {
        val message = HelloMessage(id = 1, name = "x".repeat(n = LARGE_NAME_LENGTH))
        val buffers = chunksOf(body = lineOf(message = message), size = SMALL_CHUNK)
        val (decoded, elapsed) = measureTimedValue { decodeAll(buffers = buffers) }
        assertEquals(expected = listOf<Any>(message), actual = decoded)
        assertTrue(actual = elapsed < TIME_LIMIT, message = "Took $elapsed")
    }

    @Test
    fun releasesEveryBufferOnCancel() {
        val buffers = messages.map { bufferOf(bytes = "${lineOf(message = it)}\n".encodeToByteArray()) }
        StepVerifier.create(decode(buffers = buffers), 1)
            .expectNext(messages.first())
            .thenCancel()
            .verify()
        assertAllReleased(buffers = buffers)
    }

    @Test
    fun releasesEveryBufferOnError() {
        val bodies = listOf("{\"id\":\n", "${lineOf(message = messages[0])}\n", "${lineOf(message = messages[1])}\n")
        val buffers = bodies.map { bufferOf(bytes = it.encodeToByteArray()) }
        StepVerifier.create(decode(buffers = buffers))
            .expectError(GhostJsonException::class.java)
            .verify()
        assertAllReleased(buffers = buffers)
    }

    private fun assertAllReleased(
        buffers: List<DataBuffer>
    ) {
        val openBuffers = buffers.count { (it as NettyDataBuffer).nativeBuffer.refCnt() > 0 }
        assertEquals(expected = 0, actual = openBuffers)
    }

    private fun assertDecodesWithAnyChunkSize(
        body: String
    ) {
        for (size in 1..body.encodeToByteArray().size) {
            val buffers = chunksOf(body = body, size = size)
            assertEquals(
                expected = messages,
                actual = decodeAll(buffers = buffers),
                message = "chunk size $size"
            )
            assertAllReleased(buffers = buffers)
        }
    }

    private fun bufferOf(
        bytes: ByteArray
    ): DataBuffer = bufferFactory.allocateBuffer(bytes.size).write(bytes)

    private fun chunksOf(
        body: String,
        size: Int
    ): List<DataBuffer> = body.encodeToByteArray()
        .asList()
        .chunked(size = size) { bufferOf(bytes = it.toByteArray()) }

    private fun decode(
        buffers: List<DataBuffer>
    ): Flux<Any> = decoder.decode(
        inputStream = Flux.fromIterable(buffers),
        elementType = ResolvableType.forClass(HelloMessage::class.java),
        mimeType = GhostSpringMediaTypes.MIME_APPLICATION_X_NDJSON,
        hints = null
    )

    private fun decodeAll(
        buffers: List<DataBuffer>
    ): List<Any> = decode(buffers = buffers).collectList().block().orEmpty()

    private fun lineOf(
        message: HelloMessage
    ): String = """{"id":${message.id},"name":"${message.name}"}"""

    private companion object {
        const val LARGE_NAME_LENGTH = 8_000_000
        const val SMALL_CHUNK = 256
        val TIME_LIMIT = 3.seconds
    }
}
