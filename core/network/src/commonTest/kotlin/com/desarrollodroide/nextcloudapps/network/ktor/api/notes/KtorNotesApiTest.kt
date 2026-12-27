package com.desarrollodroide.nextcloudapps.network.ktor.api.notes

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorNotesApiTest {

    private val server = RecordingServer()
    private val api = KtorNotesApi(server.client, server.sessionProvider, server.json)

    private val note = """{"id":7,"title":"Shopping","content":"Milk","etag":"abc"}"""

    private suspend fun assertSends(request: String, call: suspend KtorNotesApi.() -> Any?) =
        server.assertSends(request, base = "/index.php/apps/notes/api/v1") { api.call() }

    private fun sentHeader(name: String) = server.requests.last().headers[name]

    @Test
    fun `notes are read and changed`() = runTest {
        assertSends("GET /notes") { getNotes() }
        assertSends(
            "GET /notes?category=Work&exclude=content&pruneBefore=1700000000&chunkSize=100&chunkCursor=next"
        ) {
            getNotes(
                category = "Work",
                exclude = "content",
                pruneBefore = 1_700_000_000,
                chunkSize = 100,
                chunkCursor = "next"
            )
        }
        assertSends("GET /notes/7") { getNote(7) }
        assertSends("GET /notes/7?exclude=content") { getNote(7, exclude = "content") }
        assertSends("DELETE /notes/7") { deleteNote(7) }
    }

    @Test
    fun `only what a note has is sent`() = runTest {
        assertSends("POST /notes {}") { createNote() }
        assertSends("""POST /notes {"title":"Shopping","content":"Milk","category":"Home","favorite":true}""") {
            createNote("Shopping", "Milk", "Home", favorite = true)
        }
        assertSends("PUT /notes/7 {}") { updateNote(7) }
        // To leave something empty is a change too.
        assertSends("""PUT /notes/7 {"title":"Shopping","content":"","category":"","favorite":false}""") {
            updateNote(7, title = "Shopping", content = "", category = "", favorite = false)
        }
        assertEquals("application/json", server.requests.last().body.contentType.toString())
    }

    @Test
    fun `the ETag goes in what is read and in what is overwritten`() = runTest {
        server.answer = "[]"
        api.getNotes(ifNoneMatch = "\"abc\"")
        assertEquals("\"abc\"", sentHeader(HttpHeaders.IfNoneMatch))
        api.getNotes()
        assertNull(sentHeader(HttpHeaders.IfNoneMatch))

        server.answer = note
        api.updateNote(7, content = "Milk", ifMatch = "abc")
        assertEquals("\"abc\"", sentHeader(HttpHeaders.IfMatch))
        api.updateNote(7, content = "Milk")
        assertNull(sentHeader(HttpHeaders.IfMatch))
    }

    @Test
    fun `what the server answers is read`() = runTest {
        server.answer = "[$note]"
        assertEquals(listOf(7), api.getNotes().map { it.id })

        server.answer = note
        val notes = listOf(api.getNote(7), api.createNote("Shopping"), api.updateNote(7))
        assertEquals(listOf(7, 7, 7), notes.map { it.id })
    }

    /** With the ETag of a list that did not arrive whole, the old notes would pass for the newest. */
    @Test
    fun `the ETag is kept once the notes have been read`() = runTest {
        server.etag = "\"abc\""
        server.answer = "[{"
        assertFails { api.getNotes() }
        assertNull(api.lastNotesEtag)

        server.answer = "[]"
        api.getNotes()
        assertEquals("\"abc\"", api.lastNotesEtag)

        server.etag = null
        api.getNotes()
        assertEquals("\"abc\"", api.lastNotesEtag)
    }

    @Test
    fun `notes that have not changed are not an error`() = runTest {
        server.status = HttpStatusCode.NotModified

        assertFailsWith<NotModifiedException> { api.getNotes(ifNoneMatch = "\"abc\"") }
    }

    /** With any other error the note is still there, and here it would be gone. */
    @Test
    fun `only a note that is already gone is taken for deleted`() = runTest {
        server.status = HttpStatusCode.NotFound
        api.deleteNote(7)

        server.status = HttpStatusCode.InternalServerError
        assertEquals(500, assertFailsWith<HttpException> { api.deleteNote(7) }.statusCode)
    }
}
