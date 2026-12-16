package com.ghost.serialization.integration

import com.ghost.serialization.Ghost
import com.ghost.serialization.integration.model.TagsProbe
import org.junit.jupiter.api.Test
import java.util.LinkedList
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * Generated serializers read `List` fields by index, so a list that walks its nodes on each read (`LinkedList`)
 * made the write quadratic.
 */
class GhostListFieldIterationTest {

    @Test
    fun linkedListFieldIsWrittenLikeAnArrayList() {
        for (size in 0..MAX_SMALL_SIZE) {
            val tags = List(size = size) { "tag $it" }
            val expected = Ghost.encodeToString(value = TagsProbe(tags = tags, count = size))
            val linked = TagsProbe(tags = LinkedList(tags), count = size)
            assertEquals(expected = expected, actual = Ghost.encodeToString(value = linked))
            assertEquals(expected = expected, actual = Ghost.encodeToBytes(value = linked).decodeToString())
        }
    }

    @Test
    fun longLinkedListFieldIsWrittenInLinearTime() {
        val probe = TagsProbe(tags = LinkedList(List(size = LONG_SIZE) { "tag $it" }), count = LONG_SIZE)
        val (json, elapsed) = measureTimedValue { Ghost.encodeToString(value = probe) }
        assertTrue(actual = elapsed < TIME_LIMIT, message = "Took $elapsed")
        assertEquals(expected = probe, actual = Ghost.deserialize<TagsProbe>(json))
    }

    private companion object {
        const val LONG_SIZE = 300_000
        const val MAX_SMALL_SIZE = 3
        val TIME_LIMIT = 2.seconds
    }
}
