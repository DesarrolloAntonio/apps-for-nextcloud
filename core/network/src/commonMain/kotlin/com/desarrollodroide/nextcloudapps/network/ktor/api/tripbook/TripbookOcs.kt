package com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook

import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject

/** Where the OCS APIs of the server start: the one of Tripbook, and its own ones. */
internal const val OCS_BASE = "/ocs/v2.php"
internal const val TRIPBOOK = "/apps/tripbook/api/v1"

/** The `ocs.data` of the answer. */
internal suspend fun NextcloudRequests.ocsData(
    what: String,
    method: HttpMethod,
    path: String,
    fill: HttpRequestBuilder.() -> Unit = {}
): JsonElement {
    val text = send(what, method, path) {
        parameter("format", "json")
        fill()
    }.bodyAsText()
    // A page of the sync has hundreds of rows, and whoever asks may be the screen.
    return withContext(Dispatchers.Default) {
        Json.parseToJsonElement(text).jsonObject.getValue("ocs").jsonObject.getValue("data")
    }
}
