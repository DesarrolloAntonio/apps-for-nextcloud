package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorDeckAttachmentsApiTest {

    private val server = RecordingServer()
    private val api = KtorDeckAttachmentsApi(server.client, server.sessionProvider, server.json)

    private val attachment = """{"id":8,"cardId":3,"type":"deck_file","data":"photo.jpg","lastModified":1,
        "createdAt":1,"createdBy":"qa"}"""

    private suspend fun assertSends(request: String, call: suspend KtorDeckAttachmentsApi.() -> Any?) =
        server.assertSends(request, base = "/index.php/apps/deck/api/v1.1/boards/7/stacks/2/cards/3") { api.call() }

    @Test
    fun `attachments are read and deleted`() = runTest {
        assertSends("GET /attachments") { getAttachments(7, 2, 3) }
        assertSends("DELETE /attachments/deck_file/8") { deleteAttachment(7, 2, 3, 8) }
        assertSends("DELETE /attachments/file/8") { deleteAttachment(7, 2, 3, 8, type = "file") }

        server.status = HttpStatusCode.OK
        server.answer = "[$attachment]"
        assertEquals(listOf(8), api.getAttachments(7, 2, 3).map { it.id })
    }

    /** Without `data` the server refuses it, although it does not use it. Without the type, it has to guess it. */
    @Test
    fun `a file goes up with its name and its type`() = runTest {
        server.answer = attachment

        val uploaded = api.uploadAttachment(7, 2, 3, "photo.jpg", "bytes".encodeToByteArray())

        assertEquals(8, uploaded.id)
        val separator = "--NextcloudAppsAttachmentBoundary"
        assertEquals(
            """
            POST /nc/index.php/apps/deck/api/v1.1/boards/7/stacks/2/cards/3/attachments $separator
            Content-Disposition: form-data; name=type
            Content-Length: 9

            deck_file
            $separator
            Content-Disposition: form-data; name=data
            Content-Length: 0


            $separator
            Content-Disposition: form-data; name=file; filename="photo.jpg"
            Content-Type: image/jpeg
            Content-Length: 5

            bytes
            $separator--
            """.trimIndent(),
            server.asked.single().replace("\r\n", "\n")
        )
        val request = server.requests.single()
        assertEquals(
            "multipart/form-data; boundary=NextcloudAppsAttachmentBoundary", request.body.contentType.toString()
        )
        assertEquals("Basic cWE6YXBwLXB3", request.headers[HttpHeaders.Authorization])
    }

    /** A photo over a slow connection takes minutes. What matters is that something moves. */
    @Test
    fun `an upload is given up when nothing moves and not for taking long`() = runTest {
        server.answer = attachment

        api.uploadAttachment(7, 2, 3, "photo.jpg", ByteArray(1))

        assertEquals(
            HttpTimeoutConfig.INFINITE_TIMEOUT_MS to 60_000L,
            server.timeout?.let { it.requestTimeoutMillis to it.socketTimeoutMillis }
        )
    }

    @Test
    fun `an upload that is refused says the status`() = runTest {
        server.status = HttpStatusCode.PayloadTooLarge
        server.answer = """{"status":413,"message":"Too large"}"""

        val refusal = assertFailsWith<HttpException> { api.uploadAttachment(7, 2, 3, "photo.jpg", ByteArray(1)) }

        assertEquals(413, refusal.statusCode)
        assertEquals(UiMessage.SERVER_ANSWERED.text("413 Payload Too Large"), refusal.uiText())
    }
}
