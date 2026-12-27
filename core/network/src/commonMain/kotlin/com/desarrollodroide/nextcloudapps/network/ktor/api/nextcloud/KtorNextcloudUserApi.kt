package com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.OcsUserSearchResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.Json

internal class KtorNextcloudUserApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : NextcloudUserApi {

    private val requests = NextcloudRequests(
        httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorNextcloudUserApi"), isOcs = true
    )

    private companion object {
        const val API_BASE_PATH = "/ocs/v2.php/core/autocomplete"
    }

    override suspend fun searchUsers(
        search: String,
        itemType: String,
        shareTypes: List<Int>,
        limit: Int
    ): OcsUserSearchResponse =
        requests.send("search users", HttpMethod.Get, "/get", saysWhy = true) {
            parameter("search", search)
            parameter("itemType", itemType)
            parameter("limit", limit)
            parameter("format", "json")
            shareTypes.forEachIndexed { index, type -> parameter("shareTypes[$index]", type) }
        }.decode(json)
}
