package com.desarrollodroide.nextcloudapps.network.ktor

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.headers
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Default JSON configuration for serialization
 */
val defaultJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    prettyPrint = true
    coerceInputValues = true
}

/**
 * Add common Nextcloud headers to the request
 */
@OptIn(ExperimentalEncodingApi::class)
fun HttpRequestBuilder.nextcloudHeaders(session: SessionInfo) {
    val credentials = "${session.username}:${session.appPassword}"
    val encodedCredentials = Base64.encode(credentials.encodeToByteArray())
    
    headers {
        append(HttpHeaders.Authorization, "Basic $encodedCredentials")
        append(HttpHeaders.Accept, ContentType.Application.Json.toString())
        append("OCS-APIRequest", "true")
    }
    contentType(ContentType.Application.Json)
}