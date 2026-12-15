package com.heimdall.fps.transport

/** Implementations must support cancellation and release partially started resources in stop. */
interface TimestatsTransport {
    val id: String
    suspend fun isAvailable(): Boolean
    suspend fun start(): Result<Unit>
    /** Raw stdout for -clear -enable, -dump -clear, -dump or -disable. */
    suspend fun runTimestatsCommand(args: String): Result<String>
    suspend fun getForegroundPackage(): String?
    suspend fun stop()
}
