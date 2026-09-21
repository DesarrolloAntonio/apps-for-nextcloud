package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest

/**
 * El PUT de un marcador con **todo lo pendiente y sólo eso** (QA17-07-02 / QA17-07b-03): los campos
 * que apunta `pendingFields`, o la fila entera si es de una versión anterior que no los apuntaba.
 *
 * Lo usan la cola y el guardado en línea. Que el guardado en línea mandase sólo el campo recién
 * editado y diera la fila por subida perdía lo que la cola aún no había subido: un título cambiado sin
 * red desaparecía al editar la descripción en cuanto volvía la red (medido).
 */
internal fun BookmarkEntity.peticionConLoPendiente(): UpdateBookmarkRequest {
    val tocados = pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
    fun tocado(campo: String) = tocados == null || campo in tocados
    return UpdateBookmarkRequest(
        url = if (tocado("url")) url else null,
        title = if (tocado("title")) title else null,
        description = if (tocado("description")) description else null,
        tags = if (tocado("tags")) (if (tags.isBlank()) emptyList() else tags.split("|")) else null,
        folders = if (tocado("folders")) {
            if (folders.isBlank()) emptyList() else folders.split("|").mapNotNull { it.toIntOrNull() }
        } else {
            null
        }
    )
}
