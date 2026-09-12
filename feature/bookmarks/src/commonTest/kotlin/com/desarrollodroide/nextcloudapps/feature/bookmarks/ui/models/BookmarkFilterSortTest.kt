package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Dónde tiene sentido ofrecer el selector de orden (QA-A3-13).
 */
class BookmarkFilterSortTest {

    @Test
    fun `las vistas cuyo orden se aplica de verdad lo ofrecen`() {
        listOf(
            BookmarkFilter.ALL,
            BookmarkFilter.ROOT,
            BookmarkFilter.ARCHIVED,
            BookmarkFilter.UNTAGGED
        ).forEach { assertTrue(it.admiteOrden, "$it debería ofrecer el orden") }
    }

    @Test
    fun `las de orden fijo y las que vienen directas del servidor no`() {
        // La pareja negativa: sin esto, «lo ofrecen» pasaría igual con un `true` constante, que es
        // justo el estado del que venimos —el menú se abría en Recent y la lista no cambiaba—.
        listOf(
            BookmarkFilter.RECENT,
            BookmarkFilter.FREQUENTLY_CLICKED,
            BookmarkFilter.SHARED_WITH_YOU,
            BookmarkFilter.DUPLICATED,
            BookmarkFilter.BROKEN_LINKS,
            BookmarkFilter.TRASH
        ).forEach { assertFalse(it.admiteOrden, "$it no aplica el orden elegido") }
    }

    @Test
    fun `no se olvida ningun filtro`() {
        // Si mañana se añade un filtro nuevo, este test obliga a decidir en qué lado cae.
        assertEquals(10, BookmarkFilter.entries.size)
    }
}
