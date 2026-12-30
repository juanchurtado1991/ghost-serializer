package com.ghost.serialization.parser.yaml

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.yaml.exception.GhostYamlException
import com.ghost.serialization.yaml.exception.hintForYamlError

@OptIn(InternalGhostApi::class)
internal fun GhostYamlFlatReader.yamlError(
    message: String,
    errorPosition: Int = position
): Nothing {
    throw GhostYamlException(
        baseMessage = message,
        hint = message.hintForYamlError(),
        position = errorPosition.coerceAtMost(maximumValue = limit),
        source = rawData,
    )
}
