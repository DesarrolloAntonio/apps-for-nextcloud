package com.desarrollodroide.nextcloudapps.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The bug was one of resolution: ids came from `epochSeconds`, so two entities created in the
 * same second shared an id and Room's `onConflict = REPLACE` made the second one delete the first.
 */
class TempIdsTest {

    @Test
    fun `a thousand consecutive ids are all distinct`() {
        // They are generated in the same millisecond, which is exactly the case that failed.
        val ids = (1..1000).map { TempIds.next() }
        assertEquals(1000, ids.toSet().size, "there are repeated ids: two entities would overwrite each other in Room")
    }

    @Test
    fun `always negative and never -1`() {
        repeat(500) {
            val id = TempIds.next()
            assertTrue(id < 0, "a temporary id has to be negative to tell it apart from the server's")
            // -1 means "root folder" in Bookmarks; using it as a temporary id would be a disaster.
            assertTrue(id != -1, "-1 is reserved")
        }
    }

    @Test
    fun `isTemp tells local from server`() {
        assertTrue(TempIds.isTemp(TempIds.next()))
        assertFalse(TempIds.isTemp(42), "a server id is not temporary")
        assertFalse(TempIds.isTemp(-1), "-1 is the root folder, not a pending entity")
    }
}
