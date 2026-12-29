package com.ghost.serialization.compiler.schema

import com.ghost.serialization.compiler.codegen.JsonStringEscaping

/** Writes a schema held as maps, lists, strings and booleans as compact JSON, in the order it was built. */
internal object JsonSchemaText {

    private const val ARRAY_CLOSE = "]"
    private const val ARRAY_OPEN = "["
    private const val COLON = ":"
    private const val COMMA = ","
    private const val OBJECT_CLOSE = "}"
    private const val OBJECT_OPEN = "{"
    private const val QUOTE = "\""

    fun render(
        value: Any?
    ): String = when (value) {
        is Map<*, *> -> value.entries.joinToString(
            separator = COMMA,
            prefix = OBJECT_OPEN,
            postfix = OBJECT_CLOSE
        ) { (key, member) -> quote(text = key.toString()) + COLON + render(value = member) }

        is List<*> -> value.joinToString(
            separator = COMMA,
            prefix = ARRAY_OPEN,
            postfix = ARRAY_CLOSE
        ) { render(value = it) }

        is Boolean -> value.toString()
        else -> quote(text = value.toString())
    }

    private fun quote(
        text: String
    ): String = QUOTE + JsonStringEscaping.escape(text = text) + QUOTE
}
