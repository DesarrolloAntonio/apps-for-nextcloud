package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.headers
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType

fun HttpRequestBuilder.nextcloudHeaders(session: SessionInfo, includeOcsHeader: Boolean = false) {
    headers {
        append(HttpHeaders.Authorization, session.authHeader)
        append(HttpHeaders.Accept, ContentType.Application.Json.toString())
        if (includeOcsHeader) {
            append("OCS-APIRequest", "true")
        }
    }
    contentType(ContentType.Application.Json)
}

