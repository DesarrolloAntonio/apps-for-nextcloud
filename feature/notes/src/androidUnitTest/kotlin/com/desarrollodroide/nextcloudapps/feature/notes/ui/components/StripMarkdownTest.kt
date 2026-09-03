package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * El resumen de dos líneas que se ve en cada fila de la lista.
 *
 * Vive en `androidUnitTest` y no en `commonTest` porque `stripMarkdown` es de `androidMain`: iOS
 * tiene su propia copia en Swift (`NoteContentUtils.preview`). Si tocas una, toca la otra.
 */
class StripMarkdownTest {

    @Test
    fun `el guion bajo dentro de una palabra NO es enfasis`() {
        // Regresión medida en device el 2026-09-02: la fila pintaba `OFFLINEEDITBACK`.
        // La regla vieja era `_{1,3}(.*?)_{1,3}`, que leía `_EDIT_` como cursiva.
        assertEquals(
            "sin categoria OFFLINE_EDIT_BACK",
            stripMarkdown("sin categoria OFFLINE_EDIT_BACK")
        )
        assertEquals("QA_Note1 cuerpo", stripMarkdown("# QA_Note1\n\ncuerpo"))
    }

    @Test
    fun `el guion bajo suelto SI es enfasis`() {
        // La pareja negativa: sin esto, «no se come los guiones» pasaría también si el limpiador
        // simplemente hubiese dejado de tocar los `_`.
        assertEquals("hola mundo", stripMarkdown("_hola_ mundo"))
        assertEquals("hola mundo", stripMarkdown("__hola__ mundo"))
    }

    @Test
    fun `una tabla no se cuela en el resumen`() {
        // Antes salía: "H1 [ ] tarea pendiente [x] tarea hecha negrita y code | a | b | |---|---| …"
        assertEquals(
            "a b 1 2",
            stripMarkdown("| a | b |\n|---|---|\n| 1 | 2 |")
        )
    }

    @Test
    fun `las casillas de tarea pierden el corchete`() {
        assertEquals(
            "tarea pendiente tarea hecha",
            stripMarkdown("- [ ] tarea pendiente\n- [x] tarea hecha")
        )
    }

    @Test
    fun `la nota de QA entera queda legible`() {
        val nota = "# H1\n\n- [ ] tarea pendiente\n- [x] tarea hecha\n\n" +
            "**negrita** y `code`\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n" +
            "> cita\n\n[enlace](https://nextcloud.com)"
        assertEquals(
            "H1 tarea pendiente tarea hecha negrita y code a b 1 2 cita enlace",
            stripMarkdown(nota)
        )
    }

    @Test
    fun `colapsa los espacios y recorta`() {
        // QA 2026-08-11: una nota que empieza con línea en blanco dejaba el «…» del desbordamiento
        // solo, en una línea para él.
        assertEquals("1x30 11x30,66", stripMarkdown("\n1x30\n\n11x30,66\n"))
    }
}
