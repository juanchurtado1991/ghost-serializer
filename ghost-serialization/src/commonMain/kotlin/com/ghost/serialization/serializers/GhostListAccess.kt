package com.ghost.serialization.serializers

import com.ghost.serialization.InternalGhostApi

/**
 * This list when reading an element by index takes constant time, or a copy that has that property.
 *
 * Generated serializers loop over `List` fields by index, which avoids an iterator per list. On a list without
 * [RandomAccess], such as `LinkedList`, each read walks the list again, so writing the field was quadratic.
 */
@InternalGhostApi
fun <T> List<T>.asRandomAccessList(): List<T> = if (this is RandomAccess) this else ArrayList(this)
