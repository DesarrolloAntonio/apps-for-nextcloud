package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.defaultForFilePath
import kotlinx.serialization.json.Json

internal class KtorDeckAttachmentsApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : DeckAttachmentsApi {

    private val requests =
        NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorDeckAttachmentsApi"))

    private companion object {
        const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
        const val UPLOAD_SOCKET_TIMEOUT_MS = 60_000L
    }

    private fun attachments(boardId: Int, stackId: Int, cardId: Int) =
        "/boards/$boardId/stacks/$stackId/cards/$cardId/attachments"

    override suspend fun getAttachments(boardId: Int, stackId: Int, cardId: Int): List<AttachmentDTO> =
        requests.send("fetch attachments", HttpMethod.Get, attachments(boardId, stackId, cardId)).decode(json)

    override suspend fun uploadAttachment(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray,
        type: String
    ): AttachmentDTO =
        // The body says WHY; without it a Deck 400 cannot be diagnosed.
        requests.send(
            "upload attachment", HttpMethod.Post, attachments(boardId, stackId, cardId), saysWhy = true
        ) {
            // A photo over a slow connection takes minutes: it is given up when nothing moves, not for taking long.
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = UPLOAD_SOCKET_TIMEOUT_MS
            }
            setBody(multipartBody(type, fileName, fileData))
        }.decode(json)

    override suspend fun deleteAttachment(boardId: Int, stackId: Int, cardId: Int, attachmentId: Int, type: String) {
        // In v1.1 the route carries the TYPE before the id: `/attachments/{type}/{id}`. With the
        // v1.0 form (`/attachments/{id}`) the server answers **405 Method Not Allowed**.
        requests.send(
            "delete attachment", HttpMethod.Delete, "${attachments(boardId, stackId, cardId)}/$type/$attachmentId"
        )
    }

    /**
     * The multipart body of the attachment.
     *
     * It is built by hand instead of with `submitFormWithBinaryData` for two reasons: the default Ktor boundary
     * is made of 32 concatenated `Random.nextInt().toString(16)` — and `nextInt()` is signed, so the separator
     * ends up full of dashes and close to the 70-character maximum of RFC 2046 — and the file part needs its
     * `Content-Type`, or the server has to guess the mimetype.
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
