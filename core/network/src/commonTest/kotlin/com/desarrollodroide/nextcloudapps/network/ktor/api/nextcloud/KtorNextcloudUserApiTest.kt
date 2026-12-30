package com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud

import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorNextcloudUserApiTest {

    private val server = RecordingServer()
    private val api = KtorNextcloudUserApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, call: suspend KtorNextcloudUserApi.() -> Any?) =
        server.assertSends(request, base = "/ocs/v2.php/core/autocomplete", isOcs = true) { api.call() }

    @Test
    fun `people are searched by what is written`() = runTest {
        assertSends(
            "GET /get?search=bea+g&itemType=deck-board&limit=10&format=json&shareTypes%5B0%5D=0&shareTypes%5B1%5D=1"
        ) { searchUsers("bea g") }
        assertSends("GET /get?search=bea&itemType=folder&limit=50&format=json&shareTypes%5B0%5D=7") {
            searchUsers("bea", itemType = "folder", shareTypes = listOf(7), limit = 50)
        }
    }

    @Test
    fun `the people found are read`() = runTest {
        server.answer = """{"ocs":{"meta":{"status":"ok","statuscode":200},"data":[{"id":"bea","label":"Bea"}]}}"""

        assertEquals(listOf("bea"), api.searchUsers("be").ocs.data.map { it.id })
    }
}
