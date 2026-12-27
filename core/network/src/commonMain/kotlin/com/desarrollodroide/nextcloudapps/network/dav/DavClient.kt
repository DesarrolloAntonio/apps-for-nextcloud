package com.desarrollodroide.nextcloudapps.network.dav

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess

/**
 * Asks WebDAV what is in a folder. It is apart from the client of the other calls because on Android that one only knows
 * the usual methods of HTTP, and `PROPFIND` is not one of them.
 */
internal fun interface DavClient {

    /** The answer, in XML. */
    suspend fun propfind(url: String, authHeader: String, body: String): String
}

/** For a client that can send any method, as the one of iOS. */
internal class KtorDavClient(private val httpClient: HttpClient) : DavClient {

    override suspend fun propfind(url: String, authHeader: String, body: String): String {
        val response = httpClient.request(url) {
            method = HttpMethod("PROPFIND")
            headers.append(HttpHeaders.Authorization, authHeader)
            headers.append("Depth", "1")
            setBody(TextContent(body, ContentType.Application.Xml))
        }
        if (!response.status.isSuccess()) throw HttpException(response.status.value, "PROPFIND: ${response.status}")
        return response.bodyAsText()
    }
}

/** Whichever it is, [session] knows of a password that the server does not take any more. */
internal expect fun createDavClient(httpClient: HttpClient, session: NextcloudNetworkSession): DavClient
