package com.desarrollodroide.nextcloudapps.e2e.deck

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Minimal client for the Deck REST API, **to set up and clean up** the tests, not to test.
 *
 * ## Why it exists
 *
 * The card suites used to share the columns of a seeded board (`card_tests` → `stack1`,
 * `filter_tests` → `main`). A test that failed halfway left its cards there, and the next suite
 * tripped over them: «Add card» scrolled below the bar, `By.textContains` matched the wrong card,
 * the color of «Active Simple» stayed set... `CardE2ETest` gave 7, 0 and 6 passes out of 8 on the
 * SAME build.
 *
 * Now each test creates **its own column** `QA_E2E_<Suite>_<n>` in the seeded board, fills it
 * through the API if it needs starting cards, works only inside it and deletes it when done (see
 * [BaseE2ETest.createOwnColumns]). Deleting the column takes its cards with it, whatever happens
 * in the test. And at the start any `QA_E2E_*` columns left by an aborted run are swept.
 *
 * It only touches what carries the [PREFIX] prefix. Credentials come from [E2ETestConfig] and are
 * never printed.
 */
object DeckTestApi {

    const val PREFIX = "QA_E2E_"

    private val base: String
        get() = E2ETestConfig.serverUrl.trimEnd('/') + "/index.php/apps/deck/api/v1.0"

    private val pool = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "DeckTestApi").apply { isDaemon = true }
    }

    /**
     * A request with a **hard** 30 s deadline (on top of the connection timeouts): if the tunnel to
     * the server leaves a TLS read hanging, the test fails with an error instead of waiting forever
     * and taking the whole run with it. If it does not return in time the connection is cut and the
     * request is retried.
     */
    private fun request(method: String, path: String, body: JSONObject? = null): String {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            var conn: HttpURLConnection? = null
            val future = pool.submit<String> {
                val c = (URL(base + path).openConnection() as HttpURLConnection).also { conn = it }
                c.requestMethod = method
                val a = E2ETestConfig.accountA
                val raw = "${a.username}:${a.appPassword}"
                c.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(raw.toByteArray()))
                c.setRequestProperty("OCS-APIRequest", "true")
                c.setRequestProperty("Accept", "application/json")
                // Do not reuse sockets: a pooled one that the tunnel left half dead is the suspect
                // for the hanging read.
                c.setRequestProperty("Connection", "close")
                c.connectTimeout = 15_000
                c.readTimeout = 15_000
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = c.responseCode
                if (code !in 200..299) {
                    // Without the body: it could carry account data. The code is enough.
                    c.errorStream?.close()
                    throw IllegalStateException("Deck API $method $path → HTTP $code")
                }
                c.inputStream.bufferedReader().use { it.readText() }
            }
            try {
                return future.get(30, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: Exception) {
                future.cancel(true)
                runCatching { conn?.disconnect() }
                lastError = (e as? java.util.concurrent.ExecutionException)?.cause as? Exception ?: e
                // A short pause: right after `goOnline()` the tunnel to the server takes a while to come back.
                if (attempt < 2) Thread.sleep(2_000)
            }
        }
        throw lastError!!
    }

    // ==================== BOARDS AND COLUMNS ====================

    /** Id of the live (not deleted) board with exactly that title. */
    fun boardId(title: String): Int {
        val boards = JSONArray(request("GET", "/boards"))
        for (i in 0 until boards.length()) {
            val b = boards.getJSONObject(i)
            if (b.getString("title") == title && b.optLong("deletedAt", 0L) == 0L && !b.optBoolean("archived")) {
                return b.getInt("id")
            }
        }
        throw AssertionError("The seeded board «$title» does not exist on the server (see E2E_SERVER_SETUP.md)")
    }

    /** Live columns of the board: title → id. */
    fun stacks(boardId: Int): Map<String, Int> {
        val arr = JSONArray(request("GET", "/boards/$boardId/stacks"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .associate { it.getString("title") to it.getInt("id") }
    }

    /**
     * Creates a column. Use a negative [order] so it comes out **first** on the board: the app sorts
     * them by ascending `order` and the seeded ones are at 0 and 999, so on a phone the test's own
     * column is the one on screen as soon as the board opens.
     */
    fun createStack(boardId: Int, title: String, order: Int): Int {
        require(title.startsWith(PREFIX)) { "Only $PREFIX* columns may be created" }
        val json = JSONObject(request("POST", "/boards/$boardId/stacks", JSONObject().put("title", title).put("order", order)))
        return json.getInt("id")
    }

    fun deleteStack(boardId: Int, stackId: Int) {
        request("DELETE", "/boards/$boardId/stacks/$stackId")
    }

    /** Deletes the `QA_E2E_*` columns on the board (leftovers from aborted runs). */
    fun deleteLeftoverStacks(boardId: Int): Int {
        var n = 0
        stacks(boardId).filterKeys { it.startsWith(PREFIX) }.values.forEach { id ->
            runCatching { deleteStack(boardId, id) }.onSuccess { n++ }
        }
        return n
    }

    /** Deletes the live `QA_E2E_*` boards (leftovers from aborted runs). */
    fun deleteLeftoverBoards(): Int {
        val boards = JSONArray(request("GET", "/boards"))
        var n = 0
        for (i in 0 until boards.length()) {
            val b = boards.getJSONObject(i)
            if (!b.getString("title").startsWith(PREFIX) || b.optLong("deletedAt", 0L) != 0L) continue
            runCatching { request("DELETE", "/boards/${b.getInt("id")}") }.onSuccess { n++ }
        }
        return n
    }

    // ==================== CARDS (starting fixture) ====================

    /** Creates a card and returns its id. [duedate] is ISO-8601, or null. */
    fun createCard(boardId: Int, stackId: Int, title: String, order: Int = 0, duedate: String? = null): Int {
        val body = JSONObject().put("title", title).put("type", "plain").put("order", order)
        if (duedate != null) body.put("duedate", duedate)
        return JSONObject(request("POST", "/boards/$boardId/stacks/$stackId/cards", body)).getInt("id")
    }

    fun labelId(boardId: Int, labelTitle: String): Int {
        val labels = JSONObject(request("GET", "/boards/$boardId")).getJSONArray("labels")
        for (i in 0 until labels.length()) {
            val l = labels.getJSONObject(i)
            if (l.getString("title") == labelTitle) return l.getInt("id")
        }
        throw AssertionError("Board $boardId has no label «$labelTitle»")
    }

    fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId/assignLabel", JSONObject().put("labelId", labelId))
    }

    fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) {
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId/assignUser", JSONObject().put("userId", userId))
    }

    /** Marks the card done. The Deck PUT replaces everything: the title is sent and the rest empty. */
    fun markDone(boardId: Int, stackId: Int, cardId: Int, title: String, doneIso: String = "2026-02-04T10:34:12+00:00") {
        val body = JSONObject()
            .put("title", title).put("type", "plain").put("order", 0)
            .put("owner", E2ETestConfig.username).put("description", "")
            .put("duedate", JSONObject.NULL).put("done", doneIso)
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId", body)
    }

    fun archive(boardId: Int, stackId: Int, cardId: Int) {
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId/archive")
    }

    /** Titles of the (non-archived) cards in a column, as the server has them. */
    fun cardTitles(boardId: Int, stackId: Int): List<String> {
        val s = JSONObject(request("GET", "/boards/$boardId/stacks/$stackId"))
        val cards = s.optJSONArray("cards") ?: return emptyList()
        return (0 until cards.length()).map { cards.getJSONObject(it).getString("title") }
    }
}
