package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * The requests to one app of the server, signed with the session. What it means that the answer is not a good one is
 * decided here, once for all of them.
 *
 * @property basePath where the API of that app starts.
 * @property isOcs whether they go with the header of the OCS APIs, which answer nothing without it.
 */
internal class NextcloudRequests(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val basePath: String,
    private val logger: Logger,
    private val isOcs: Boolean = false
) {
    /**
     * Sends it and gives back the answer, which is a good one: with any other it throws.
     *
     * @param what completes "Failed to …" in the error: "delete note 7".
     * @param saysWhy whether what the server writes in a refusal goes in the error too. It is for the ones who read it:
     *   the log, and whoever looks for a reason in it.
     * @param fill the parameters, the body and whatever else is only of this one.
     */
    suspend fun send(
        what: String,
        method: HttpMethod,
        path: String,
        saysWhy: Boolean = false,
        fill: HttpRequestBuilder.() -> Unit = {}
    ): HttpResponse {
        val session = sessionProvider()
        logger.d { "${method.value} $basePath$path" }
        val response = httpClient.request("${session.baseUrl}$basePath$path") {
            this.method = method
            nextcloudHeaders(session, includeOcsHeader = isOcs)
            fill()
        }
        if (response.status == HttpStatusCode.NotModified) throw NotModifiedException("Not modified: $basePath$path")
        if (!response.status.isSuccess()) {
            val reason = if (saysWhy) ". Error: ${response.textOrNothing()}" else ""
            throw HttpException(response.status.value, "Failed to $what: ${response.status}$reason")
        }
        return response
    }

    private suspend fun HttpResponse.textOrNothing(): String = try {
        bodyAsText()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ""
    }
}

/** The body, which is JSON, read whole. */
internal suspend inline fun <reified T> HttpResponse.decode(json: Json): T = json.decodeFromString(bodyAsText())
