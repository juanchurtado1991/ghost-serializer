package com.ghost.serialization

/**
 * Marks the API that parses, walks and rebuilds `RawJson` documents: it is new, and may change in
 * any release until the marker is removed.
 */
@RequiresOptIn(
    level = RequiresOptIn.Level.ERROR,
    message = "This raw JSON API is experimental and may change in any release."
)
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.TYPEALIAS,
    AnnotationTarget.CONSTRUCTOR
)
annotation class ExperimentalGhostRawJsonApi
