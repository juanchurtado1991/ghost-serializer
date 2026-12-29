package com.ghost.serialization.parser.yaml

import com.ghost.serialization.InternalGhostApi
import com.ghost.serialization.yaml.exception.GhostYamlException
import com.ghost.serialization.yaml.exception.hintForYamlError

@OptIn(InternalGhostApi::class)
internal fun GhostYamlFlatReader.yamlError(message: String): Nothing {
    throw GhostYamlException(
        baseMessage = message,
        hint = message.hintForYamlError(),
        position = position.coerceAtMost(maximumValue = limit),
        source = rawData,
    )
}
