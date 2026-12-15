package com.heimdall.fps.transport

import java.util.ServiceConfigurationError
import java.util.ServiceLoader

/** Public no-arg implementations must be cheap and side-effect free.
 * Android passes its Application. Open resources only in transport.start().
 */
interface TimestatsTransportFactory {
    fun create(platformContext: Any): TimestatsTransport
}

object TransportDiscovery {
    /** Bad optional service metadata must not prevent application startup. */
    fun first(loader: ClassLoader): TimestatsTransportFactory? = try {
        ServiceLoader.load(TimestatsTransportFactory::class.java, loader).firstOrNull()
    } catch (_: ServiceConfigurationError) {
        null
    } catch (_: LinkageError) {
        null
    } catch (_: SecurityException) {
        null
    }
}
