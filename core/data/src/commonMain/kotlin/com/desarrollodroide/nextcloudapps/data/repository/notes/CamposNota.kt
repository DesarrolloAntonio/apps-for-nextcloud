package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO

/**
 * Los campos de una nota que el usuario ha cambiado y aún no han subido (QA17-07b-01).
 *
 * Hacen falta para leer bien un **412**. El servidor cambia el `etag` de la nota con cualquier
 * cambio —también marcarla favorita desde la web—, así que un 412 no dice qué campo chocó. Antes se
 * miraba sólo el contenido: si coincidía, «el servidor ya tiene lo nuestro», y la fila se daba por
 * subida. Cambiar la categoría sin red mientras otro marcaba la nota favorita acababa así: la
 * categoría nunca se mandaba y el siguiente refresco la devolvía a la vieja, sin aviso (medido).
 */
internal object CamposNota {
    const val TITULO = "title"
    const val CONTENIDO = "content"
    const val CATEGORIA = "category"
    const val FAVORITA = "favorite"

    /** `null` = fila encolada por una versión anterior, que no los apuntaba. */
    fun leer(guardados: String?): Set<String>? =
        guardados?.split(",")?.filter { it.isNotBlank() }?.toSet()

    /**
     * Lo que esta edición cambia de verdad respecto a la fila, sumado a lo que ya estaba pendiente.
     *
     * `null` si la fila ya estaba pendiente desde una versión anterior: no se sabe qué tocó, así que
     * se sigue subiendo entera hasta que suba.
     */
    fun tocados(
        existente: NoteEntity,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Set<String>? {
        val previos = leer(existente.pendingFields)
        if (previos == null && existente.syncStatus in PENDIENTES_DE_ANTES) return null
        return buildSet {
            if (title != null && title != existente.title) add(TITULO)
            if (content != null && content != existente.content) add(CONTENIDO)
            if (category != null && category != existente.category) add(CATEGORIA)
            if (favorite != null && favorite != existente.favorite) add(FAVORITA)
        } + previos.orEmpty()
    }

    private val PENDIENTES_DE_ANTES = setOf(NotesSyncStatus.PENDING_UPDATE, NotesSyncStatus.CONFLICT)
}

/** Qué hacer con una edición que el servidor ha contestado con 412. */
internal sealed interface Desenlace412 {
    /** El servidor ya tiene lo que mandábamos: fue nuestra propia escritura. */
    data class YaEstaba(val remoto: Note) : Desenlace412

    /** Otro cambió campos que no son los nuestros: se reenvían los nuestros sobre su `etag`. */
    data class Reenviar(val remoto: Note) : Desenlace412

    data class SoloLectura(val remoto: Note) : Desenlace412

    /** El contenido chocó de verdad: lo decide el usuario. */
    data class Conflicto(val remoto: Note) : Desenlace412

    /**
     * No se pudo leer la versión del servidor (la red se cortó justo después del 412). No hay nada
     * que comparar: aparcarlo como conflicto enseñaba un conflicto contra un lado VACÍO. Se queda
     * pendiente y el siguiente intento lo decide con datos (autopass 2026-10-07).
     */
    data object SinLeer : Desenlace412
}

/**
 * Sólo el **contenido** puede ser un conflicto: es lo único que dos personas escriben a la vez y no
 * se puede mezclar. Si lo que choca es otro campo, lo nuestro se reenvía y lo del otro se queda.
 *
 * Una fila sin campos apuntados ([tocados] `null`) se juzga como antes: por el contenido.
 */
internal fun desenlace412(local: NoteEntity, remoto: Note?, tocados: Set<String>?): Desenlace412 {
    if (remoto == null) return Desenlace412.SinLeer
    val campos = tocados ?: setOf(CamposNota.CONTENIDO)
    fun igual(campo: String) = when (campo) {
        CamposNota.TITULO -> remoto.title == local.title
        CamposNota.CONTENIDO -> remoto.content == local.content
        CamposNota.CATEGORIA -> remoto.category == local.category
        CamposNota.FAVORITA -> remoto.favorite == local.favorite
        else -> true
    }
    return when {
        campos.all(::igual) -> Desenlace412.YaEstaba(remoto)
        remoto.readonly -> Desenlace412.SoloLectura(remoto)
        CamposNota.CONTENIDO in campos && !igual(CamposNota.CONTENIDO) -> Desenlace412.Conflicto(remoto)
        else -> Desenlace412.Reenviar(remoto)
    }
}

/** El PUT con sólo los campos tocados (todos, si la fila no los apuntaba). */
internal suspend fun NotesApi.subirTocados(local: NoteEntity, tocados: Set<String>?, ifMatch: String?): NoteDTO {
    fun va(campo: String) = tocados == null || campo in tocados
    return updateNote(
        id = local.id,
        title = local.title.takeIf { va(CamposNota.TITULO) },
        content = local.content.takeIf { va(CamposNota.CONTENIDO) },
        category = local.category.takeIf { va(CamposNota.CATEGORIA) },
        favorite = local.favorite.takeIf { va(CamposNota.FAVORITA) },
        ifMatch = ifMatch
    )
}
