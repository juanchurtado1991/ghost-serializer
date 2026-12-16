@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.parser.bytes.extensions.readMap
import com.ghost.serialization.parser.streaming.nextInt
import com.ghost.serialization.parser.streaming.nextKey
import com.ghost.serialization.parser.streaming.readMap
import com.ghost.serialization.parser.strings.nextInt
import com.ghost.serialization.parser.strings.nextKey
import com.ghost.serialization.parser.strings.readMap
import com.ghost.serialization.yaml.ghostYamlInternalUseFlatReader
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals

/** A decoded `Map` iterates in document order, with a repeated key in its first position. */
class GhostMapOrderTest {

    private val keys = listOf("zeta", "alpha", "mike", "bravo", "yankee", "charlie") + (40 downTo 1).map { "key$it" }
    private val json = (keys + keys.first()).joinToString(separator = ",", prefix = "{", postfix = "}") { "\"$it\":1" }

    @Test
    fun bytesReaderKeepsTheOrder() {
        val map = ghostInternalUseFlatReader(bytes = json.encodeToByteArray()) { reader ->
            reader.readMap(keyParser = { reader.nextKey() }, valueParser = { reader.nextInt() })
        }
        assertEquals(expected = keys, actual = map.keys.toList())
    }

    @Test
    fun streamingReaderKeepsTheOrder() {
        val map = ghostInternalUseSource(source = Buffer().writeUtf8(string = json)) { reader ->
            reader.readMap(keyParser = { reader.nextKey() }, valueParser = { reader.nextInt() })
        }
        assertEquals(expected = keys, actual = map.keys.toList())
    }

    @Test
    fun stringReaderKeepsTheOrder() {
        val map = ghostInternalUseStringReader(json = json) { reader ->
            reader.readMap(keyParser = { reader.nextKey() }, valueParser = { reader.nextInt() })
        }
        assertEquals(expected = keys, actual = map.keys.toList())
    }

    @Test
    fun yamlReaderKeepsTheOrder() {
        val yaml = keys.joinToString(separator = "\n") { "$it: 1" }
        val map = ghostYamlInternalUseFlatReader(bytes = yaml.encodeToByteArray()) { reader ->
            reader.readMap(keyParser = { reader.nextKey() }, valueParser = { reader.nextInt() })
        }
        assertEquals(expected = keys, actual = map.keys.toList())
    }
}
