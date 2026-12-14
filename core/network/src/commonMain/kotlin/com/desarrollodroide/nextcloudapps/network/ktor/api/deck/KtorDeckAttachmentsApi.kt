package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.*
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.http.*
import kotlinx.serialization.json.Json

internal class KtorDeckAttachmentsApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : DeckAttachmentsApi {

    private val logger = Logger.withTag("KtorDeckAttachmentsApi")

    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
    }

    override suspend fun getAttachments(
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): List<AttachmentDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"
        logger.d { "Getting attachments for card: $cardId" }

        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch attachments with status: ${response.status}"
            )
        }

        return response.body<List<AttachmentDTO>>()
    }

    override suspend fun getAttachmentFile(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int
    ): ByteArray {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
        logger.d { "Getting attachment file: $attachmentId" }

        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch attachment file with status: ${response.status}"
            )
        }

        return response.body()
    }

    override suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"
        logger.d { "Uploading attachment: $fileName to card: $cardId" }

        // The `data` sent in [multipartBody] is mandatory: without it Deck 1.18.3 answers 400 with an
        // empty body. See the note there.
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(multipartBody(type, fileName, fileData))
        }

        if (!response.status.isSuccess()) {
            // The body says WHY; without it a Deck 400 cannot be diagnosed.
            val body = runCatching { response.bodyAsText() }.getOrDefault("")
            throw HttpException(
                response.status.value,
                "Failed to upload attachment with status: ${response.status} — $body"
            )
        }

        return response.body()
    }

    override suspend fun updateAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO {
        val session = sessionProvider()
        // In v1.1 the route carries the TYPE before the id: `/attachments/{type}/{id}`. With the
        // v1.0 form (`/attachments/{id}`) the server answers **405 Method Not Allowed**.
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$type/$attachmentId"
        logger.d { "Updating attachment: $attachmentId" }

        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(multipartBody(type, fileName, fileData))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update attachment with status: ${response.status}"
            )
        }

        return response.body()
    }

    override suspend fun deleteAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ) {
        val session = sessionProvider()
        // In v1.1 the route carries the TYPE before the id: `/attachments/{type}/{id}`. With the
        // v1.0 form (`/attachments/{id}`) the server answers **405 Method Not Allowed**.
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$type/$attachmentId"
        logger.d { "Deleting attachment: $attachmentId" }

        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete attachment with status: ${response.status}"
            )
        }
    }

    override suspend fun restoreAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ) {
        val session = sessionProvider()
        // Same reason as in [deleteAttachment]: in v1.1 the TYPE goes before the id.
        val url =
            "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId" +
                "/attachments/$type/$attachmentId/restore"
        logger.d { "Restoring attachment: $attachmentId" }

        val response = httpClient.put(url) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to restore attachment with status: ${response.status}"
            )
        }
    }
    /**
     * The multipart body of the attachment.
     *
     * It is built by hand instead of with `submitFormWithBinaryData` for two minor reasons: the
     * Ktor boundary is made of 32 concatenated `Random.nextInt().toString(16)` — and `nextInt()`
     * is signed, so the separator ends up full of dashes and close to the 70-character maximum of
     * RFC 2046 — and the file part had no `Content-Type`, so the server had to guess the mimetype.
     * **Neither was the cause of the 400** (see [uploadAttachment]); this just leaves nothing to
     * chance.
     */
    private fun multipartBody(type: String, fileName: String, fileData: ByteArray) =
        MultiPartFormDataContent(
            parts = formData {
                append("type", type)
                // Without this field Deck 1.18.3 returns **400 with an empty body**: `data` is a
                // mandatory controller parameter and, if it is missing, Nextcloud does not even
                // build the call (hence no error message). For `deck_file` its value does not
                // matter — the server fills it with the uploaded file name — but it has to be
                // there. Without `data`: 400; with an empty `data`: 200.
                append("data", "")
                append(
                    key = "file",
                    value = fileData,
                    headers = Headers.build {
                        append(HttpHeaders.ContentType, guessContentType(fileName).toString())
                        append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                    }
                )
            },
            boundary = "NextcloudAppsAttachmentBoundary"
        )

    /** Type by extension; anything not recognized goes as generic binary. */
    private fun guessContentType(fileName: String): ContentType =
        ContentType.defaultForFilePath(fileName)

}
