package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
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

        // El `data` que viaja en [multipartBody] es obligatorio: sin él, Deck 1.18.3 responde
        // 400 con el cuerpo vacío. Ver la nota allí.
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(multipartBody(type, fileName, fileData))
        }

        if (!response.status.isSuccess()) {
            // El cuerpo dice POR QUÉ; sin él un 400 de Deck no se puede diagnosticar.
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
        // En v1.1 la ruta lleva el TIPO antes del id: `/attachments/{type}/{id}`. Con la forma
        // de v1.0 (`/attachments/{id}`) el servidor responde **405 Method Not Allowed**
        // —comprobado el 2026-08-06—, que es lo que le pasaba al botón de borrar.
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
        // En v1.1 la ruta lleva el TIPO antes del id: `/attachments/{type}/{id}`. Con la forma
        // de v1.0 (`/attachments/{id}`) el servidor responde **405 Method Not Allowed**
        // —comprobado el 2026-08-06—, que es lo que le pasaba al botón de borrar.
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
        // Mismo motivo que en [deleteAttachment]: en v1.1 el TIPO va antes del id. Además la ruta
        // acababa en `/rest` —truncada—, así que esta llamada nunca pudo funcionar.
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
     * El cuerpo multipart del adjunto.
     *
     * Se construye a mano en vez de con `submitFormWithBinaryData` por dos motivos menores:
     * el boundary de Ktor sale de concatenar 32 `Random.nextInt().toString(16)` —y `nextInt()`
     * es con signo, así que el separador acaba lleno de guiones y rozando el máximo de 70
     * caracteres del RFC 2046—, y la parte del fichero iba sin `Content-Type`, con lo que el
     * servidor tenía que adivinar el mimetype. **Ninguna de las dos era la causa del 400**
     * (ver [uploadAttachment]); es sólo que así no se deja nada al azar.
     */
    private fun multipartBody(type: String, fileName: String, fileData: ByteArray) =
        MultiPartFormDataContent(
            parts = formData {
                append("type", type)
                // Sin este campo, Deck 1.18.3 devuelve **400 con el cuerpo vacío**: `data` es un
                // parámetro obligatorio del controlador y, si no llega, Nextcloud ni siquiera
                // construye la llamada (de ahí que no haya mensaje de error). Para `deck_file` su
                // valor da igual —el servidor lo rellena con el nombre del fichero subido—, pero
                // tiene que venir. Comprobado contra el servidor el 2026-08-06: sin `data`, 400;
                // con `data` vacío, 200.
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

    /** Tipo por extensión; lo que no se reconoce va como binario genérico. */
    private fun guessContentType(fileName: String): ContentType =
        ContentType.defaultForFilePath(fileName)

}
