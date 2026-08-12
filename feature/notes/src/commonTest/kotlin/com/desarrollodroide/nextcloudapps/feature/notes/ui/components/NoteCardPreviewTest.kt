package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * El preview de la tarjeta de nota. Sacado de la pasada de QA del 2026-08-11.
 */
class NoteCardPreviewTest {

    @Test
    fun `la linea en blanco de Markdown no parte el preview en dos`() {
        // El caso real que lo destapó: la nota «1×30» del servidor empieza con línea en blanco,
        // que es lo normal en Markdown. Sin colapsar, la segunda línea del preview quedaba vacía
        // y el «…» de `maxLines = 2` aparecía SOLO, en una línea para él.
        val preview = stripMarkdown("1×30\n\n11×30,66   \n367,26")

        assertEquals("1×30 11×30,66 367,26", preview)
        assertFalse(preview.contains("\n"), "el preview es de una tirada, no puede llevar saltos")
    }

    @Test
    fun `sigue quitando el markdown`() {
        // La pareja negativa: colapsar los blancos no puede haberse comido el resto del trabajo.
        assertEquals(
            "Titulo negrita cursiva codigo enlace",
            stripMarkdown("# Titulo\n**negrita** _cursiva_ `codigo` [enlace](http://x.com)")
        )
    }

    @Test
    fun `las vinetas y las citas siguen desapareciendo`() {
        assertEquals("uno dos citado", stripMarkdown("- uno\n- dos\n> citado"))
    }
}
