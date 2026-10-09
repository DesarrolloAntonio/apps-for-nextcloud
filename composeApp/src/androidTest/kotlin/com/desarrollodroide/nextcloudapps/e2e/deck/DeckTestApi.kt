package com.desarrollodroide.nextcloudapps.e2e.deck

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Cliente mínimo de la API REST de Deck **para preparar y limpiar** los tests, no para probar.
 *
 * ## Por qué existe
 *
 * Las suites de tarjetas compartían las columnas de un tablero sembrado (`card_tests` → `stack1`,
 * `filter_tests` → `main`). Un test que caía a mitad dejaba sus tarjetas ahí, y la suite siguiente
 * tropezaba con ellas: «Add card» bajaba por debajo de la barra, `By.textContains` acertaba la
 * tarjeta equivocada, el color de «Active Simple» se quedaba puesto… `CardE2ETest` daba 7, 0 y 6
 * de 8 sobre el MISMO build (2026-10-09).
 *
 * Ahora cada test se crea **su propia columna** `QA_E2E_<Suite>_<n>` en el tablero sembrado, la
 * rellena por API si necesita tarjetas de partida, trabaja sólo dentro de ella y la borra al acabar
 * (ver [BaseE2ETest.createOwnColumns]). Borrar la columna se lleva sus tarjetas, pase lo que pase en
 * el test. Y al empezar se barren las `QA_E2E_*` que dejara una pasada abortada.
 *
 * Sólo toca lo que lleva el prefijo [PREFIX]. Credenciales de [E2ETestConfig]: nunca se imprimen.
 */
object DeckTestApi {

    const val PREFIX = "QA_E2E_"

    private val base: String
        get() = E2ETestConfig.serverUrl.trimEnd('/') + "/index.php/apps/deck/api/v1.0"

    private val pool = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "DeckTestApi").apply { isDaemon = true }
    }

    /**
     * Una petición con plazo **duro** de 30 s (además de los `timeout` de la conexión): si el túnel
     * hasta el NAS deja una lectura TLS colgada, el test falla con un error en vez de quedarse
     * esperando para siempre y llevarse la pasada entera. Si no vuelve a tiempo se corta la conexión
     * y se reintenta.
     */
    private fun request(method: String, path: String, body: JSONObject? = null): String {
        var ultimo: Exception? = null
        repeat(3) { intento ->
            var conn: HttpURLConnection? = null
            val futuro = pool.submit<String> {
                val c = (URL(base + path).openConnection() as HttpURLConnection).also { conn = it }
                c.requestMethod = method
                val a = E2ETestConfig.accountA
                val raw = "${a.username}:${a.appPassword}"
                c.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(raw.toByteArray()))
                c.setRequestProperty("OCS-APIRequest", "true")
                c.setRequestProperty("Accept", "application/json")
                // Sin reutilizar sockets: uno del pool que el túnel dejó medio muerto es el
                // sospechoso de la lectura colgada.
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
                    // Sin el cuerpo: podría llevar datos de la cuenta. El código basta.
                    c.errorStream?.close()
                    throw IllegalStateException("Deck API $method $path → HTTP $code")
                }
                c.inputStream.bufferedReader().use { it.readText() }
            }
            try {
                return futuro.get(30, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: Exception) {
                futuro.cancel(true)
                runCatching { conn?.disconnect() }
                ultimo = (e as? java.util.concurrent.ExecutionException)?.cause as? Exception ?: e
                // Un respiro: justo tras `goOnline()` el túnel hasta el NAS tarda en rehacerse.
                if (intento < 2) Thread.sleep(2_000)
            }
        }
        throw ultimo!!
    }

    // ==================== TABLEROS Y COLUMNAS ====================

    /** Id del tablero vivo (no borrado) con ese título exacto. */
    fun boardId(title: String): Int {
        val boards = JSONArray(request("GET", "/boards"))
        for (i in 0 until boards.length()) {
            val b = boards.getJSONObject(i)
            if (b.getString("title") == title && b.optLong("deletedAt", 0L) == 0L && !b.optBoolean("archived")) {
                return b.getInt("id")
            }
        }
        throw AssertionError("No existe el tablero sembrado «$title» en el servidor (ver E2E_SERVER_SETUP.md)")
    }

    /** Columnas vivas del tablero: título → id. */
    fun stacks(boardId: Int): Map<String, Int> {
        val arr = JSONArray(request("GET", "/boards/$boardId/stacks"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .associate { it.getString("title") to it.getInt("id") }
    }

    /**
     * Crea una columna. [order] negativo para que salga **la primera** del tablero: la app las
     * ordena por `order` ascendente y las sembradas van en 0 y 999, así que en el teléfono la
     * columna propia es la que está en pantalla nada más abrir el tablero.
     */
    fun createStack(boardId: Int, title: String, order: Int): Int {
        require(title.startsWith(PREFIX)) { "Sólo se crean columnas $PREFIX*" }
        val json = JSONObject(request("POST", "/boards/$boardId/stacks", JSONObject().put("title", title).put("order", order)))
        return json.getInt("id")
    }

    fun deleteStack(boardId: Int, stackId: Int) {
        request("DELETE", "/boards/$boardId/stacks/$stackId")
    }

    /** Borra las columnas `QA_E2E_*` que haya en el tablero (restos de pasadas abortadas). */
    fun deleteLeftoverStacks(boardId: Int): Int {
        var n = 0
        stacks(boardId).filterKeys { it.startsWith(PREFIX) }.values.forEach { id ->
            runCatching { deleteStack(boardId, id) }.onSuccess { n++ }
        }
        return n
    }

    // ==================== TARJETAS (fixture de partida) ====================

    /** Crea una tarjeta y devuelve su id. [duedate] en ISO-8601, o null. */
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
        throw AssertionError("El tablero $boardId no tiene la etiqueta «$labelTitle»")
    }

    fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId/assignLabel", JSONObject().put("labelId", labelId))
    }

    fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) {
        request("PUT", "/boards/$boardId/stacks/$stackId/cards/$cardId/assignUser", JSONObject().put("userId", userId))
    }

    /** Marca hecha. El PUT de Deck es de reemplazo total: se manda el título y lo demás vacío. */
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

    /** Títulos de las tarjetas (no archivadas) de una columna, tal como los tiene el servidor. */
    fun cardTitles(boardId: Int, stackId: Int): List<String> {
        val s = JSONObject(request("GET", "/boards/$boardId/stacks/$stackId"))
        val cards = s.optJSONArray("cards") ?: return emptyList()
        return (0 until cards.length()).map { cards.getJSONObject(it).getString("title") }
    }
}
