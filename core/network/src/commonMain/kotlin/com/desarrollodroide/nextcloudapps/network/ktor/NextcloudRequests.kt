package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.AppNotOnServerException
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
     * @param refusal what to throw instead of an [HttpException], from the status and what the server writes: for the
     *   ones that tell the user why. With null, the usual.
     * @param fill the parameters, the body and whatever else is only of this one.
     */
    suspend fun send(
        what: String,
        method: HttpMethod,
        path: String,
        saysWhy: Boolean = false,
        refusal: ((HttpStatusCode, String) -> Exception?)? = null,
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
            val answer = if (saysWhy || isOcs || refusal != null) response.textOrNothing() else ""
            refusal?.invoke(response.status, answer)?.let { throw it }
            // As with `failWithoutTheApp`: it is not about one thing that somebody has deleted, and it has to wait.
            if (isOcs && NO_SUCH_API in answer) throw AppNotOnServerException("Failed to $what: ${response.status}")
            val reason = if (saysWhy) ". Error: $answer" else ""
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

    private companion object {
        /**
         * What the server answers itself, with a 404, for an OCS address that nobody attends: the app is off because an
         * update does not support it yet. The 404 of an app, about one of its things, carries a 404 here too.
         */
        val NO_SUCH_API = Regex("\"statuscode\"\\s*:\\s*998\\b")
    }
}

/** The body, which is JSON, read whole. */
internal suspend inline fun <reified T> HttpResponse.decode(json: Json): T = json.decodeFromString(bodyAsText())
