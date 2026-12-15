@file:OptIn(InternalGhostApi::class)

package com.ghost.serialization

import com.ghost.serialization.contract.AbstractGhostRegistry
import com.ghost.serialization.contract.GhostRegistry
import com.ghost.serialization.contract.GhostSerializer
import com.ghost.serialization.serializers.StringSerializer
import java.net.URL
import java.util.Enumeration
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Looking up a type with no serializer used to repeat the whole classpath discovery each time. These tests count
 * discoveries through the context class loader that [java.util.ServiceLoader] reads.
 */
class GhostUnregisteredTypeLookupTest {

    private val originalLoader = Thread.currentThread().contextClassLoader
    private val countingLoader = CountingLoader(parent = originalLoader)

    @BeforeTest
    fun useCountingLoader() {
        Thread.currentThread().contextClassLoader = countingLoader
        Ghost.resetForTest()
    }

    @AfterTest
    fun restoreLoader() {
        Thread.currentThread().contextClassLoader = originalLoader
        Ghost.resetForTest()
    }

    @Test
    fun anotherContextLoaderDiscoversAgain() {
        assertNull(actual = Ghost.getSerializer(clazz = Unregistered::class))
        val otherLoader = CountingLoader(parent = originalLoader)
        Thread.currentThread().contextClassLoader = otherLoader
        assertNull(actual = Ghost.getSerializer(clazz = Unregistered::class))
        assertEquals(expected = 1, actual = otherLoader.discoveries)
    }

    @Test
    fun repeatedLookupsDoNotRepeatTheDiscovery() {
        repeat(times = LOOKUPS) {
            assertNull(actual = Ghost.getSerializer(clazz = Unregistered::class))
        }
        val discoveries = countingLoader.discoveries
        assertTrue(actual = discoveries in 1..MAX_DISCOVERIES, message = "Discovered $discoveries times")
    }

    @Test
    fun typeIsFoundOnceItsRegistryIsAdded() {
        assertNull(actual = Ghost.getSerializer(clazz = Unregistered::class))
        Ghost.addRegistry(registry = LateRegistry(isReady = { true }))
        assertSame<Any?>(expected = StringSerializer, actual = Ghost.getSerializer(clazz = Unregistered::class))
    }

    @Test
    fun typeIsFoundOnceItsRegistryResolvesIt() {
        var isReady = false
        val discovered = RememberedRegistries(discovery = listOf(LateRegistry(isReady = { isReady })))
        Ghost.discoveredRegistries = discovered
        assertNull(actual = Ghost.getSerializer(clazz = Unregistered::class))
        isReady = true
        assertSame<Any?>(expected = StringSerializer, actual = Ghost.getSerializer(clazz = Unregistered::class))
    }

    @Test
    fun unfinishedIterationIsNotRemembered() {
        val expected = listOf<GhostRegistry>(LateRegistry(isReady = { true }), LateRegistry(isReady = { true }))
        val registries = RememberedRegistries(discovery = expected)
        assertSame(expected = expected.first(), actual = registries.first())
        assertEquals(expected = expected, actual = registries.toList())
        assertEquals(expected = expected, actual = registries.toList())
    }

    private class CountingLoader(
        parent: ClassLoader?
    ) : ClassLoader(parent) {

        var discoveries = 0
            private set

        override fun getResources(
            name: String
        ): Enumeration<URL> {
            if (name == SERVICE_FILE) discoveries++
            return super.getResources(name)
        }
    }

    private class LateRegistry(
        private val isReady: () -> Boolean
    ) : AbstractGhostRegistry() {

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> getSerializer(
            clazz: KClass<T>
        ): GhostSerializer<T>? {
            val resolves = isReady() && clazz == Unregistered::class
            return if (resolves) StringSerializer as GhostSerializer<T> else null
        }
    }

    private class Unregistered

    private companion object {
        const val LOOKUPS = 50

        /** A garbage collection between two lookups may force another discovery. */
        const val MAX_DISCOVERIES = 5

        const val SERVICE_FILE = "META-INF/services/com.ghost.serialization.contract.GhostRegistry"
    }
}
