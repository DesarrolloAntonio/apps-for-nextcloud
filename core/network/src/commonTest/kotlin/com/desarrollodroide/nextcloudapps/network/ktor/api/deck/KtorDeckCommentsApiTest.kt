package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorDeckCommentsApiTest {

    private val server = RecordingServer()
    private val api = KtorDeckCommentsApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, call: suspend KtorDeckCommentsApi.() -> Any?) =
        server.assertSends(request, base = "/ocs/v2.php/apps/deck/api/v1.1", isOcs = true) { api.call() }

    private fun ocs(data: String) = """{"ocs":{"meta":{"status":"ok","statuscode":200,"message":"OK"},"data":$data}}"""

    private val comment = """{"id":9,"objectId":3,"message":"Hi","actorId":"bea","actorType":"users",
        "actorDisplayName":"Bea","creationDateTime":"2030-01-02T10:00:00+00:00"}"""

    @Test
    fun `comments are read and changed`() = runTest {
        assertSends("GET /cards/3/comments?limit=20&offset=0") { getComments(3) }
        assertSends("GET /cards/3/comments?limit=50&offset=100") { getComments(3, limit = 50, offset = 100) }
        assertSends("""POST /cards/3/comments {"message":"Hi"}""") { createComment(3, "Hi") }
        assertSends("""POST /cards/3/comments {"message":"Hi","parentId":8}""") { createComment(3, "Hi", parentId = 8) }
        assertSends("""PUT /cards/3/comments/9 {"message":"Bye"}""") { updateComment(3, 9, "Bye") }
        assertSends("DELETE /cards/3/comments/9") { deleteComment(3, 9) }
    }

    @Test
    fun `what the server answers is read out of its wrapping`() = runTest {
        server.answer = ocs("[$comment]")
        assertEquals(listOf(9), api.getComments(3).map { it.id })

        server.answer = ocs(comment)
        assertEquals(listOf(9, 9), listOf(api.createComment(3, "Hi"), api.updateComment(3, 9, "Hi")).map { it.id })

        server.answer = ocs("[]")
        api.deleteComment(3, 9)
    }
}
