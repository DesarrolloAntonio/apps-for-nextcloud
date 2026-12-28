package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject

/** Where the OCS APIs of the server start: the ones of its apps, and its own ones. */
internal const val OCS_BASE = "/ocs/v2.php"

/**
 * Like [NextcloudRequests.send], and gives back the `ocs.data` of the answer.
 *
 * @throws UnreadableAnswerException if it is not there.
 */
internal suspend fun NextcloudRequests.ocsData(
    what: String,
    method: HttpMethod,
    path: String,
    refusal: ((HttpStatusCode, String) -> Exception?)? = null,
    fill: HttpRequestBuilder.() -> Unit = {}
): JsonElement {
    val text = send(what, method, path, refusal = refusal) {
        parameter("format", "json")
        fill()
    }.bodyAsText()
    // An answer can have thousands of rows, and whoever asks may be the screen.
    return withContext(Dispatchers.Default) {
        try {
            Json.parseToJsonElement(text).jsonObject.getValue("ocs").jsonObject.getValue("data")
        } catch (e: IllegalArgumentException) {
            throw UnreadableAnswerException(e)
        } catch (e: NoSuchElementException) {
            throw UnreadableAnswerException(e)
        }
    }
}
