package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookPreferencesRepository
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set

class TripbookPreferencesRepositoryImpl(private val settings: Settings) : TripbookPreferencesRepository {

    override var sort: PlaceSort
        // One that was saved by a later version is not known here.
        get() = settings.getStringOrNull(SORT)?.let { name -> PlaceSort.entries.firstOrNull { it.name == name } }
            ?: PlaceSort.DRIVE_TIME
        set(value) {
            settings[SORT] = value.name
        }

    override var isAscending: Boolean
        get() = settings.getBoolean(IS_ASCENDING, sort.startsAscending)
        set(value) {
            settings[IS_ASCENDING] = value
        }

    override var areCollectionsInGrid: Boolean
        get() = settings.getBoolean(COLLECTIONS_IN_GRID, false)
        set(value) {
            settings[COLLECTIONS_IN_GRID] = value
        }

    private companion object {
        const val SORT = "tripbook_sort"
        const val IS_ASCENDING = "tripbook_sort_ascending"
        const val COLLECTIONS_IN_GRID = "tripbook_collections_in_grid"
    }
}
