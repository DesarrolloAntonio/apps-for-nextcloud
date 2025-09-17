package com.desarrollodroide.nextcloudapps.network.ktor

import kotlinx.serialization.json.Json

/**
 * Default JSON configuration for serialization
 */
val defaultJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    prettyPrint = true
    coerceInputValues = true
}