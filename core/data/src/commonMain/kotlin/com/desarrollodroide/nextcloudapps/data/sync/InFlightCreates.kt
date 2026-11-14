package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Las filas `PENDING_CREATE` cuyo POST está saliendo **ahora mismo** desde el repositorio.
 *
 * Al crear con red, el repositorio inserta la fila con su id temporal (para que se vea al momento)
 * y luego hace el POST. Durante ese par de segundos la fila es indistinguible de una que se quedó
 * sin subir, y si justo entonces corre el drenaje de la cola —`PendingSyncWorker` en Android, que
 * WorkManager lanza en cuanto cambia la red; la subida al volver a primer plano—, la vuelve a
 * POSTear. El servidor acaba con dos: en Notes «Título» y «Título (2)» (medido en el emulador el
 * 2026-10-18 compartiendo desde la hoja de Notes con el worker en marcha; la nota del repositorio
 * y la del drenaje salieron con tres segundos de diferencia).
 *
 * El repositorio marca la fila mientras dura su POST ([track]) y los drenajes se la saltan
 * ([isInFlight]). Si el POST falla, la marca se quita y la fila queda para el drenaje como siempre.
 * Vive en memoria a propósito: si el proceso muere a mitad, al volver no hay marca y el drenaje
 * hace lo de siempre (adoptar el gemelo si el POST llegó a salir).
 */
object InFlightCreates {

    private val ids = MutableStateFlow(emptySet<String>())

    private fun key(module: String, tempId: Int) = "$module:$tempId"

    fun isInFlight(module: String, tempId: Int): Boolean = key(module, tempId) in ids.value

    /** Ejecuta el POST de [tempId] con la marca puesta, y la quita pase lo que pase. */
    suspend fun <T> track(module: String, tempId: Int, block: suspend () -> T): T {
        val key = key(module, tempId)
        ids.update { it + key }
        try {
            return block()
        } finally {
            ids.update { it - key }
        }
    }

    const val NOTES = "notes"
    const val DECK = "deck"
    const val BOOKMARKS = "bookmarks"
    /** Carpetas de Bookmarks: su propia cola, así que su propio espacio de ids (QA 2026-11-13). */
    const val BOOKMARK_FOLDERS = "bookmark_folders"
}
