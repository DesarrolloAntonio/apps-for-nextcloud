package com.desarrollodroide.nextcloudapps.network.ktor.api

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.AttachmentDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.*
import kotlinx.serialization.json.Json

internal class KtorDeckAttachmentsApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckAttachmentsApi {

    private val logger = Logger.withTag("KtorDeckAttachmentsApi")

    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
    }

    override suspend fun getAttachments(
        boardId: Long,
        stackId: Long,
        cardId: Long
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"
        logger.d { "Uploading attachment: $fileName to card: $cardId" }

        val response = httpClient.submitFormWithBinaryData(
            url = url,
            formData = formData {
                append("type", type)
                append("file", fileData, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                })
            }
        ) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to upload attachment with status: ${response.status}"
            )
        }

        return response.body()
    }

    override suspend fun updateAttachment(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
        logger.d { "Updating attachment: $attachmentId" }

        val response = httpClient.submitFormWithBinaryData(
            url = url,
            formData = formData {
                append("type", type)
                append("file", fileData, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                })
            }
        ) {
            nextcloudHeaders(session)
            method = HttpMethod.Put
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId/rest"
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
}