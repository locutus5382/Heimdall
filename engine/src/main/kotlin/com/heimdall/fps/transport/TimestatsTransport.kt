package com.heimdall.fps.transport

/**
 * One session per instance. Respect cancellation and release partially started resources in stop.
 * Provider deadlines are shared across sequential calls, never per transport method.
 * Start (3000 ms) covers availability, start and clear/enable.
 * Read (1500 ms) covers foreground check, cumulative -dump, second foreground check and parsing.
 * Shutdown allows 1000 ms for disable and a separate 1000 ms for stop.
 * Blocking operations need their own cancellation and time bounds.
 */
interface TimestatsTransport {
    val id: String
    suspend fun isAvailable(): Boolean
    suspend fun start(): Result<Unit>
    /** Raw stdout for -clear -enable, -dump -clear, -dump or -disable. */
    suspend fun runTimestatsCommand(args: String): Result<String>
    suspend fun getForegroundPackage(): String?
    suspend fun stop()
}
