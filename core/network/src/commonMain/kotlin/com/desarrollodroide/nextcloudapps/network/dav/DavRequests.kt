package com.desarrollodroide.nextcloudapps.network.dav

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import io.ktor.http.withCharset
import io.ktor.utils.io.charsets.Charsets

/**
 * The requests of WebDAV and CalDAV, signed with the session.
 *
 * They are not like the ones of `NextcloudRequests`: what goes and comes is XML, what is written in a refusal tells what
 * was wrong, and the paths are the ones the server gives, whole and without the host.
 *
 * @param httpClient the one of `createDavHttpClient`: the other one does not know these methods.
 */
internal class DavRequests(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val logger: Logger
) {
    /** The folder the server is in ("/cloud"), or nothing. It goes before a path that is not given by the server. */
    val root: String
        get() = sessionProvider().baseUrl.withoutHost().trimEnd('/').takeIf { it.startsWith("/") }.orEmpty()

    fun address(path: String): String = sessionProvider().origin() + path

    /** Any answer comes back, also a refusal: see [refused]. */
    suspend fun send(verb: String, path: String, fill: HttpRequestBuilder.() -> Unit = {}): HttpResponse {
        val session = sessionProvider()
        logger.d { "$verb $path" }
        return httpClient.request(session.origin() + path) {
            method = HttpMethod(verb)
            header(HttpHeaders.Authorization, session.authHeader)
            fill()
        }
    }

    /** @param depth how far down it goes: "0" for [path] alone, "1" for what is inside too. */
    suspend fun sendXml(
        verb: String,
        path: String,
        body: String,
        depth: String? = null,
        fill: HttpRequestBuilder.() -> Unit = {}
    ): HttpResponse = send(verb, path) {
        depth?.let { header("Depth", it) }
        setBody(TextContent(XML_START + body, ContentType.Application.Xml.withCharset(Charsets.UTF_8)))
        fill()
    }

    /**
     * Asks for something and reads the answer.
     *
     * @param what completes "Failed to …" in the error: "read the tasks".
     */
    suspend fun ask(
        what: String,
        verb: String,
        path: String,
        body: String,
        depth: String,
        fill: HttpRequestBuilder.() -> Unit = {}
    ): DavMultistatus {
        val response = sendXml(verb, path, body, depth, fill)
        if (!response.status.isSuccess()) throw response.refused(what)
        return parseMultistatus(response.bodyAsText())
    }

    private fun SessionInfo.origin(): String =
        baseUrl.substringBefore("://") + "://" + baseUrl.substringAfter("://").substringBefore('/')

    private companion object {
        const val XML_START = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
    }
}

/**
 * What is changed is answered with a 201 or a 204. Any other good answer is of somebody in between, as the page of a
 * public wifi, and nothing has got to the server. As a 503 it waits.
 *
 * @param what as in [DavRequests.ask].
 */
internal fun HttpResponse.throwUnlessDone(what: String) {
    if (status == HttpStatusCode.Created || status == HttpStatusCode.NoContent) return
    if (!status.isSuccess()) throw refused(what)
    throw HttpException(HttpStatusCode.ServiceUnavailable.value, "Failed to $what: $status")
}

/** @param what as in [DavRequests.ask]. */
internal fun HttpResponse.refused(what: String) = HttpException(status.value, "Failed to $what: $status")
