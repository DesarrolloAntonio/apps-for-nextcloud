package com.desarrollodroide.nextcloudapps.network.dav

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The albums and the folders are asked for with another client, which the rest of the app knows nothing of. */
class OkHttpDavClientTest {

    private val session = NextcloudNetworkSession()

    /** Answers [status] to one request, and that is all. */
    private fun serverThatAnswers(status: String): String {
        val socket = ServerSocket(0)
        thread(isDaemon = true) {
            socket.use { server ->
                server.accept().use { connection ->
                    connection.getInputStream().bufferedReader().readRequest()
                    connection.getOutputStream().write(
                        "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".encodeToByteArray()
                    )
                }
            }
        }
        return "http://127.0.0.1:${socket.localPort}"
    }

    /** With its body: closing before reading it would look like a cut. */
    private fun BufferedReader.readRequest() {
        val headers = generateSequence { readLine().takeIf { it.isNotEmpty() } }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length", ignoreCase = true) }?.substringAfter(':')
        repeat(length?.trim()?.toInt() ?: 0) { read() }
    }

    private fun ask(url: String): HttpException = runBlocking {
        session.initializeSession(url, "ana", "app-pw")
        val dav = createDavClient(HttpClient(MockEngine { respond("") }), session)
        assertFailsWith { dav.propfind("$url/remote.php/dav/", session.getSessionInfo().authHeader, "x") }
    }

    @Test
    fun `a password that is not valid any more is told here too`() {
        assertEquals(401, ask(serverThatAnswers("401 Unauthorized")).statusCode)
        assertEquals(true, session.rejected.value)
    }

    @Test
    fun `any other refusal says nothing of the session`() {
        assertEquals(403, ask(serverThatAnswers("403 Forbidden")).statusCode)
        assertEquals(false, session.rejected.value)
    }
}
