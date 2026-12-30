package com.desarrollodroide.nextcloudapps.network.ktor.api.notes

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class KtorNotesApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : NotesApi {

    private val requests = NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorNotesApi"))

    /** Last ETag received from GET /notes for conditional requests */
    override var lastNotesEtag: String? = null
        private set

    private companion object {
        const val API_BASE_PATH = "/index.php/apps/notes/api/v1"
    }

    override suspend fun getNotes(
        category: String?,
        exclude: String,
        pruneBefore: Long?,
        chunkSize: Int?,
        chunkCursor: String?,
        ifNoneMatch: String?
    ): List<NoteDTO> {
        val response = requests.send("fetch notes", HttpMethod.Get, "/notes") {
            parameter("category", category)
            if (exclude.isNotEmpty()) parameter("exclude", exclude)
            parameter("pruneBefore", pruneBefore)
            parameter("chunkSize", chunkSize)
            parameter("chunkCursor", chunkCursor)
            header(HttpHeaders.IfNoneMatch, ifNoneMatch)
        }
        val notes = response.decode<List<NoteDTO>>(json)
        // After the body, which takes a while: another list may arrive in the meantime, and with its ETag these notes
        // would pass for the newest.
        response.headers[HttpHeaders.ETag]?.let { lastNotesEtag = it.trim() }
        return notes
    }

    override suspend fun getNote(id: Int, exclude: String): NoteDTO =
        requests.send("fetch note $id", HttpMethod.Get, "/notes/$id") {
            if (exclude.isNotEmpty()) parameter("exclude", exclude)
        }.decode(json)

    override suspend fun createNote(title: String, content: String, category: String, favorite: Boolean): NoteDTO {
        val body = buildJsonObject {
            if (title.isNotEmpty()) put("title", title)
            if (content.isNotEmpty()) put("content", content)
            if (category.isNotEmpty()) put("category", category)
            if (favorite) put("favorite", true)
        }
        return requests.send("create note", HttpMethod.Post, "/notes") { setBody(body.toString()) }.decode(json)
    }

    override suspend fun updateNote(
        id: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?,
        ifMatch: String?
    ): NoteDTO {
        val body = buildJsonObject {
            title?.let { put("title", it) }
            content?.let { put("content", it) }
            category?.let { put("category", it) }
            favorite?.let { put("favorite", it) }
        }
        return requests.send("update note $id", HttpMethod.Put, "/notes/$id") {
            ifMatch?.let { header(HttpHeaders.IfMatch, "\"$it\"") }
            setBody(body.toString())
        }.decode(json)
    }

    override suspend fun deleteNote(id: Int) {
        try {
            requests.send("delete note $id", HttpMethod.Delete, "/notes/$id")
        } catch (e: HttpException) {
            // With a 404 it was already gone. A 500 is a real server error, NOT an idempotent "already gone". Taken for
            // a successful delete, it would leave client and server inconsistent.
            if (e.statusCode != HttpStatusCode.NotFound.value) throw e
        }
    }
}
