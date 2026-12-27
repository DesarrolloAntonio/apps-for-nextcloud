package com.desarrollodroide.nextcloudapps.network.ktor.api.activity

import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorActivityApiTest {

    private val server = RecordingServer()
    private val api = KtorActivityApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, call: suspend KtorActivityApi.() -> Any?) =
        server.assertSends(request, base = "/ocs/v2.php/apps/activity/api/v2/activity", isOcs = true) { api.call() }

    @Test
    fun `the activity is asked for a board or for a card`() = runTest {
        assertSends("GET /filter?format=json&app=deck&object_type=deck_board&object_id=7") { getBoardActivity(7) }
        assertSends("GET /filter?format=json&app=deck&object_type=deck_card&object_id=3") { getCardActivity(3) }
    }

    @Test
    fun `what the server answers is read out of its wrapping`() = runTest {
        server.answer = """{"ocs":{"meta":{"status":"ok","statuscode":200,"message":"OK"},"data":[
            {"activity_id":5,"app":"deck","type":"deck","user":"bea","subject":"Bea has created a card",
            "object_type":"deck_card","object_id":3,"datetime":"2030-01-02T10:00:00+00:00"}]}}"""

        assertEquals(listOf(5), api.getBoardActivity(7).map { it.activityId })
        assertEquals(listOf(5), api.getCardActivity(3).map { it.activityId })
    }

    @Test
    fun `an activity that cannot be read is as if there was none`() = runTest {
        server.answer = """{"ocs":{"data":"?"}}"""

        assertEquals(emptyList(), api.getBoardActivity(7))
    }
}
