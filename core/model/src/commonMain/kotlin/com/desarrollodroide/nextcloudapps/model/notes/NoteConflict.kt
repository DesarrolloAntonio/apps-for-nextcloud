package com.desarrollodroide.nextcloudapps.model.notes

/**
 * Una nota aparcada en un conflicto 412 diferido, **con las dos versiones**.
 *
 * La bandeja de conflictos ofrece «quedarme la mía / la del servidor / las dos», y dos de esas tres
 * escriben en el servidor: es la única acción de la app que puede destruir texto del usuario. Hasta
 * el 2026-09-02 sólo se le enseñaba **el título de la nota**, así que se elegía a ciegas.
 *
 * Por eso existe este tipo en vez de reutilizar [Note]: el contenido remoto vive en la fila de Room
 * (`conflictRemoteContent`) y no en el modelo de dominio, y meterlo en [Note] habría añadido un
 * campo a un `data class` que Swift construye —los valores por defecto de Kotlin no cruzan a
 * Obj-C, así que los `doCopy(...)` de iOS se quedan cojos y Android compila igual, en silencio—.
 */
data class NoteConflict(
    /** La nota tal y como está en el device: la versión **local**, la que el usuario escribió. */
    val note: Note,
    /** El cuerpo que tiene el **servidor**, guardado al detectar el 412. */
    val remoteContent: String
) {
    val id: Int get() = note.id
    val title: String get() = note.title
    val localContent: String get() = note.content
}
