package com.desarrollodroide.nextcloudapps.network.ktor.api.notes

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NotesSettingsDTO
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class KtorNotesApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : NotesApi {

    private val logger = Logger.withTag("KtorNotesApi")

    companion object {
        private const val API_BASE_PATH = "/index.php/apps/notes/api/v1"
    }

    override suspend fun getNotes(
        category: String?,
        exclude: String,
        pruneBefore: Long?,
        chunkSize: Int?,
        chunkCursor: String?
    ): List<NoteDTO> {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/notes"
        logger.d { "GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            category?.let { parameter("category", it) }
            if (exclude.isNotEmpty()) parameter("exclude", exclude)
            pruneBefore?.let { parameter("pruneBefore", it) }
            chunkSize?.let { parameter("chunkSize", it) }
            chunkCursor?.let { parameter("chunkCursor", it) }
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch notes: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun getNote(id: Int, exclude: String): NoteDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/notes/$id"
        logger.d { "GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            if (exclude.isNotEmpty()) parameter("exclude", exclude)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch note $id: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun createNote(
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): NoteDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/notes"
        logger.d { "POST $requestUrl" }

        val body = buildJsonObject {
            if (title.isNotEmpty()) put("title", title)
            if (content.isNotEmpty()) put("content", content)
            if (category.isNotEmpty()) put("category", category)
            if (favorite) put("favorite", true)
        }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to create note: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun updateNote(
        id: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?,
        ifMatch: String?
    ): NoteDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/notes/$id"
        logger.d { "PUT $requestUrl" }

        val body = buildJsonObject {
            title?.let { put("title", it) }
            content?.let { put("content", it) }
            category?.let { put("category", it) }
            favorite?.let { put("favorite", it) }
        }

        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            ifMatch?.let { header(HttpHeaders.IfMatch, "\"$it\"") }
            setBody(body.toString())
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to update note $id: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun deleteNote(id: Int) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/notes/$id"
        logger.d { "DELETE $requestUrl" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to delete note $id: ${response.status}")
        }
    }

    override suspend fun getSettings(): NotesSettingsDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/settings"

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch settings: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }

    override suspend fun updateSettings(settings: NotesSettingsDTO): NotesSettingsDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/settings"

        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(NotesSettingsDTO.serializer(), settings))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to update settings: ${response.status}")
        }

        return json.decodeFromString(response.bodyAsText())
    }
}
