package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * La URL que sale del diálogo de editar (QA-A3-06).
 *
 * El caso de uso exige esquema (`^(https?|ftp|file)://`). Antes el diálogo mandaba lo que hubiera
 * escrito el usuario: «example.com» se iba rechazada, el diálogo ya se había cerrado —lo escrito,
 * perdido— y la lista se sustituía por un error a pantalla completa.
 */
class EditBookmarkUrlTest {

    @Test
    fun `sin esquema se completa con https, como al crear`() {
        assertEquals("https://example.com", normalizarUrl("example.com"))
        assertEquals("https://example.com/x?y=1", normalizarUrl("  example.com/x?y=1  "))
    }

    @Test
    fun `un esquema que ya viene se respeta`() {
        assertEquals("http://example.com", normalizarUrl("http://example.com"))
        assertEquals("https://example.com", normalizarUrl("https://example.com"))
        assertEquals("ftp://files.example.com", normalizarUrl("ftp://files.example.com"))
    }

    @Test
    fun `lo que no vale se rechaza en el diálogo, no en el caso de uso`() {
        // La pareja negativa: sin esto, «se completa» pasaría igual con un código que aceptara
        // cualquier cosa y volviéramos al error a pantalla completa.
        assertNull(normalizarUrl(""))
        assertNull(normalizarUrl("   "))
        assertNull(normalizarUrl("https://"))
        assertNull(normalizarUrl("https:///solo-ruta"))
    }

    @Test
    fun `una direccion con espacios dentro no vale`() {
        // QA17-05-03: «qa example» pasaba como «https://qa example», el servidor lo rechazaba con 400
        // y el cambio se quedaba pendiente para siempre («1 change couldn't sync yet — will retry»)
        // con la app enseñando una URL que el servidor nunca tuvo (medido el 2026-09-18).
        assertNull(normalizarUrl("qa example"))
        assertNull(normalizarUrl("https://qa example.com"))
        assertNull(normalizarUrl("example.com/a b"))
    }
}
