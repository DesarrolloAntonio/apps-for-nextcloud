package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Exception thrown when server returns 304 Not Modified
 * Indicates that the cached data is still valid and no update is needed
 */
class NotModifiedException(message: String = "Not Modified") : Exception(message)
