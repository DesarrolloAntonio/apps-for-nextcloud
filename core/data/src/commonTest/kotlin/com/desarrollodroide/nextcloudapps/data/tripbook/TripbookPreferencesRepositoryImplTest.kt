package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TripbookPreferencesRepositoryImplTest {

    private val settings = MapSettings()
    private fun preferences() = TripbookPreferencesRepositoryImpl(settings)

    @Test
    fun `the first time the nearest places go first and the collections in a list`() {
        assertEquals(PlaceSort.DRIVE_TIME to true, preferences().let { it.sort to it.isAscending })
        assertFalse(preferences().areCollectionsInGrid)
    }

    @Test
    fun `what is chosen is there the next time`() {
        preferences().run {
            sort = PlaceSort.RATING
            isAscending = true
            areCollectionsInGrid = true
        }
        assertEquals(PlaceSort.RATING to true, preferences().let { it.sort to it.isAscending })
        assertTrue(preferences().areCollectionsInGrid)
    }

    @Test
    fun `an order of a later version is as if there was none`() {
        settings.putString("tripbook_sort", "BY_MOOD")
        assertEquals(PlaceSort.DRIVE_TIME, preferences().sort)
    }
}
