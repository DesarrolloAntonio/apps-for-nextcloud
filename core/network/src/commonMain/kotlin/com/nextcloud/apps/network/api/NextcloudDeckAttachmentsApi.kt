package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.network.model.Attachment
import com.nextcloud.apps.network.dto.deck.AttachmentDto
import com.nextcloud.apps.network.mapper.toDomain
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudDeckAttachmentsApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudDeckAttachmentsApi")
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.0"
    }
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun HttpRequestBuilder.deckHeaders(
        username: String,
        appPassword: String
    ) {
        headers {
            append(HttpHeaders.Authorization, 
                "Basic " + Base64.encode("$username:$appPassword".encodeToByteArray()))
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
        }
    }
    
    suspend fun getAttachments(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): List<Attachment> {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"
        logger.d { "Getting attachments for card: $cardId" }
        
        val dtoList: List<AttachmentDto> = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dtoList.map { it.toDomain() }
    }
    
    suspend fun getAttachmentFile(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ): ByteArray {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
        logger.d { "Getting attachment file: $attachmentId" }
        
        return httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
    }
    
    suspend fun uploadAttachment(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): Attachment {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"
        logger.d { "Uploading attachment: $fileName to card: $cardId" }
        
        val dto: AttachmentDto = httpClient.submitFormWithBinaryData(
            url = url,
            formData = formData {
                append("type", type)
                append("file", fileData, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                })
            }
        ) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun updateAttachment(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long,
        fileName: String,
        fileData: ByteArray,
        type: String = "file"
    ): Attachment {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
        logger.d { "Updating attachment: $attachmentId" }
        
        val dto: AttachmentDto = httpClient.submitFormWithBinaryData(
            url = url,
            formData = formData {
                append("type", type)
                append("file", fileData, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                })
            }
        ) {
            deckHeaders(username, appPassword)
            method = HttpMethod.Put
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun deleteAttachment(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId"
        logger.d { "Deleting attachment: $attachmentId" }
        
        return httpClient.delete(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    suspend fun restoreAttachment(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        attachmentId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/attachments/$attachmentId/restore"
        logger.d { "Restoring attachment: $attachmentId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
        }
    }
}
