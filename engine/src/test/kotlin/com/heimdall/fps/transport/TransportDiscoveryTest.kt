package com.heimdall.fps.transport

import java.net.URLClassLoader
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class TransportDiscoveryTest {
    private fun discover(entry: String?): TimestatsTransportFactory? {
        val root = Files.createTempDirectory("fps-services").toFile()
        try {
            val name = TimestatsTransportFactory::class.java.name
            if (entry != null) {
                val file = root.resolve("META-INF/services/$name")
                file.parentFile.mkdirs()
                file.writeText(entry)
            }
            return URLClassLoader(arrayOf(root.toURI().toURL()), javaClass.classLoader).use {
                TransportDiscovery.first(it)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun absent() = assertNull(discover(null))
    @Test fun malformed() = assertNull(discover("invalid class"))
    @Test fun missingClass() = assertNull(discover("missing.Factory"))
    @Test fun firstFactoryIsLazy() {
        val name = FixtureFactory::class.java.name
        val factory = discover("$name\nmissing.Second") as FixtureFactory
        assertNull(factory.context)
        val context = Any()
        assertEquals("fixture", factory.create(context).id)
        assertSame(context, factory.context)
    }

    class FixtureFactory : TimestatsTransportFactory {
        var context: Any? = null
        override fun create(platformContext: Any): TimestatsTransport {
            context = platformContext
            return object : TimestatsTransport {
                override val id = "fixture"
                override suspend fun isAvailable() = false
                override suspend fun start() = Result.success(Unit)
                override suspend fun runTimestatsCommand(args: String) = Result.success("")
                override suspend fun getForegroundPackage(): String? = null
                override suspend fun stop() = Unit
            }
        }
    }
}
