package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.headers
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.util.AttributeKey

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

private val NotAllowed = AttributeKey<Unit>("UnauthorizedMeansNotAllowed")

/**
 * For the apps that answer 401 when the user cannot do something, and not only when the session is not valid: a 401 to
 * this request does not close the session. Whoever sends it has to find out which of the two it was.
 */
fun HttpRequestBuilder.unauthorizedMeansNotAllowed() = attributes.put(NotAllowed, Unit)

internal val HttpRequestBuilder.closesSessionIfUnauthorized: Boolean get() = NotAllowed !in attributes
