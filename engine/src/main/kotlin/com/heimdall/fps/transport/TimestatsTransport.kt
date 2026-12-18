package com.heimdall.fps.transport

/**
 * One session per instance. Respect cancellation and release partially started resources in stop.
 * Provider deadlines are shared across sequential calls, never per transport method.
 * Start (3000 ms) covers availability and connection.
 * Read (1500 ms) covers foreground check, cumulative -dump, second foreground check and parsing.
 * Shutdown allows 1000 ms for local cleanup without modifying shared counters.
 * Blocking operations need their own cancellation and time bounds.
 */
interface TimestatsTransport {
    val id: String
    suspend fun isAvailable(): Boolean
    suspend fun start(): Result<Unit>
    /** Raw stdout for cumulative -dump only. Never change counters on reconnect or stop. */
    suspend fun runTimestatsCommand(args: String): Result<String>
    suspend fun getForegroundPackage(): String?
    suspend fun stop()
}
