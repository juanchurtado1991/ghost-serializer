package com.ghost.serialization

import com.ghost.serialization.contract.GhostRegistry
import java.lang.ref.WeakReference

/**
 * [discovery] walks the classpath through reflection and [java.util.ServiceLoader] on every iteration, and looking
 * up a type with no serializer always iterates to the end. This keeps the registries of the last complete iteration
 * and iterates those instead.
 *
 * It remembers registries, not the types they lack, so a registry is always asked and may start to resolve a type
 * later. [java.util.ServiceLoader] depends on the thread's context class loader, so another loader discovers again.
 * The reference is weak so an unloaded application is not kept alive; after a garbage collection the next lookup
 * that needs the registries discovers them again.
 */
internal class RememberedRegistries(
    private val discovery: Iterable<GhostRegistry>
) : Iterable<GhostRegistry> {

    @Volatile
    private var lastDiscovery = WeakReference<Discovered>(null)

    override fun iterator(): Iterator<GhostRegistry> {
        val contextLoader = Thread.currentThread().contextClassLoader
        val remembered = lastDiscovery.get()?.takeIf { it.contextLoader === contextLoader }
        return remembered?.registries?.iterator() ?: discoverAndRemember(contextLoader = contextLoader)
    }

    /** Stays lazy: a lookup that finds its serializer early does not pay for the rest of the discovery. */
    private fun discoverAndRemember(
        contextLoader: ClassLoader?
    ): Iterator<GhostRegistry> = iterator {
        val found = mutableListOf<GhostRegistry>()
        for (registry in discovery) {
            found += registry
            yield(value = registry)
        }
        lastDiscovery = WeakReference(
            Discovered(
                contextLoader = contextLoader,
                registries = found
            )
        )
    }

    private class Discovered(
        val contextLoader: ClassLoader?,
        val registries: List<GhostRegistry>
    )
}
