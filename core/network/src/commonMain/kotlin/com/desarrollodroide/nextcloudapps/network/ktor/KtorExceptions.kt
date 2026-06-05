package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Exception thrown when an HTTP request fails
 */
class HttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

/**
 * Thrown when a write is rejected because the server's copy changed since the
 * client last synced (e.g. HTTP 412 Precondition Failed on a note update).
 * Carries a user-facing message; the caller decides how to resolve it.
 */
class ConflictException(
    override val message: String
) : Exception(message)