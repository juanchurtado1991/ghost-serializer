@file:OptIn(ExperimentalGhostRawJsonApi::class)

package com.ghost.benchmark

import com.ghost.serialization.ExperimentalGhostRawJsonApi
import com.ghost.serialization.types.AbstractRawJsonTransformer
import com.ghost.serialization.types.RawJson
import com.ghost.serialization.types.parseUtf8
import com.ghost.serialization.types.transform
import com.sun.management.ThreadMXBean
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.lang.management.ManagementFactory

/**
 * Validates a body, reverses and rotates every nested array, and writes it back, as the HttpArena
 * `/json` endpoint does: `RawJson.transform` vs a kotlinx [JsonElement] round-trip.
 */
object RawJsonTransformBenchmark {

    private const val ARRAY_MARKER = '['.code.toByte()
    private const val BYTES_PER_KIB = 1024
    private const val ROTATION = 3L
    private val payloadSizesKib = listOf(2, 8, 24)

    /** Measures both implementations on each payload size and prints one row per measurement. */
    fun run() {
        val threadBean = ManagementFactory.getThreadMXBean() as? ThreadMXBean
        if (threadBean == null || !threadBean.isThreadAllocatedMemorySupported) {
            println("  ⚠️  ThreadMXBean not available — skipping RawJson transform benchmark.")
            return
        }
        threadBean.isThreadAllocatedMemoryEnabled = true

        println("\n  ── RawJson transform vs kotlinx JsonElement (reorder nested arrays) ──")
        for (sizeKib in payloadSizesKib) {
            measurePayload(
                threadBean = threadBean,
                sizeKib = sizeKib
            )
        }
    }

    private fun buildPayload(
        minBytes: Int
    ): String = buildString {
        append("{\"items\":[")
        var id = 0
        while (length < minBytes) {
            if (id > 0) append(',')
            append("{\"id\":$id,\"name\":\"Item number $id\",\"price\":${id * 7}.25,\"active\":true,")
            append("\"tags\":[\"fast\",\"new\",\"popular\"],")
            append("\"rating\":{\"score\":${id % 50},\"count\":${id * 3},\"history\":[1,2,3,4,5]}}")
            id++
        }
        append("],\"count\":$id}")
    }

    private fun measurePayload(
        threadBean: ThreadMXBean,
        sizeKib: Int
    ) {
        val payload = buildPayload(minBytes = sizeKib * BYTES_PER_KIB)
        val payloadBytes = payload.encodeToByteArray()
        val ghostResult = reorderWithGhost(bytes = payloadBytes)
        val kotlinxResult = reorderWithKotlinx(bytes = payloadBytes)
        check(value = ghostResult.contentEquals(other = kotlinxResult)) {
            "RawJson.transform and kotlinx disagree on the $sizeKib KiB payload"
        }

        measureBytes(
            threadBean = threadBean,
            label = "Ghost RawJson.transform ($sizeKib KiB)",
            payload = payload
        ) { bytes -> reorderWithGhost(bytes = bytes) }

        measureBytes(
            threadBean = threadBean,
            label = "kotlinx JsonElement round-trip ($sizeKib KiB)",
            payload = payload
        ) { bytes -> reorderWithKotlinx(bytes = bytes) }
    }

    private fun reorderWithGhost(
        bytes: ByteArray
    ): ByteArray = RawJson.parseUtf8(bytes = bytes)
        .transform(transformer = ReorderTransformer)
        .bytes

    private fun reorderWithKotlinx(
        bytes: ByteArray
    ): ByteArray {
        val document = Json.parseToJsonElement(string = bytes.decodeToString())
        val reordered = document.reorder()
        return Json.encodeToString(
            serializer = JsonElement.serializer(),
            value = reordered
        ).encodeToByteArray()
    }

    private fun JsonElement.reorder(): JsonElement = when (this) {
        is JsonArray -> JsonArray(content = rotatedReverse(items = this).map { it.reorder() })
        is JsonObject -> JsonObject(content = mapValues { it.value.reorder() })
        else -> this
    }

    private fun <T> rotatedReverse(
        items: List<T>
    ): List<T> {
        val size = items.size
        if (size < 2) return items
        val shift = ROTATION.mod(other = size)
        return List(size = size) { index -> items[size - 1 - (index - shift).mod(other = size)] }
    }

    private object ReorderTransformer : AbstractRawJsonTransformer() {

        override fun shouldDescend(
            value: RawJson
        ): Boolean {
            val storage = value.storage
            for (index in value.storageOffset until value.endExclusive) {
                if (storage[index] == ARRAY_MARKER) return true
            }
            return false
        }

        override fun transformElements(
            elements: List<RawJson>
        ): List<RawJson> = rotatedReverse(items = elements)
    }
}
