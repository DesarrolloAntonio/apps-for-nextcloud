package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import java.io.BufferedReader
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Answers one request with [status] and gives back what arrived. A real socket, for what a mock engine cannot tell. */
internal class OneRequestServer(status: String = "207 Multi-Status") : AutoCloseable {
    private val socket = ServerSocket(0)
    val origin = "http://127.0.0.1:${socket.localPort}"
    @Volatile var requestLine = ""
    @Volatile var body = ""

    private val worker = thread(isDaemon = true) {
        runCatching {
            socket.accept().use { client ->
                // Whole, with its body: closing before reading it would look like a cut.
                client.getInputStream().bufferedReader().readRequest()
                client.getOutputStream().write(
                    "HTTP/1.1 $status\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".encodeToByteArray()
                )
            }
        }
    }

    private fun BufferedReader.readRequest() {
        requestLine = readLine()
        val headers = generateSequence { readLine()?.takeIf { it.isNotEmpty() } }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }?.substringAfter(':')
        body = CharArray(length?.trim()?.toInt() ?: 0).also { read(it) }.concatToString()
    }

    override fun close() {
        socket.close()
        worker.join(1_000)
    }
}
