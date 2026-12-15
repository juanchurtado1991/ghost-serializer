package com.ghost.serialization

/**
 * Removes and returns this thread's pooled instance, or `null` if there is none. A pooled reader or writer
 * leaves its pool while in use, so a Ghost call made from inside a serializer gets an instance of its own
 * instead of overwriting the one the outer call is still using.
 */
internal fun <T : Any> ThreadLocal<T>.take(): T? {
    val pooled = get() ?: return null
    set(null)
    return pooled
}
