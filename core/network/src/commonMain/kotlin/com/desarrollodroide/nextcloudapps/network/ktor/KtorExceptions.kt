package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Exception thrown when an HTTP request fails
 */
class HttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)