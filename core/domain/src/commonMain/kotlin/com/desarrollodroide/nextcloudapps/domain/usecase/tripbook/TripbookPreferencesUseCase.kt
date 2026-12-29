package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookPreferencesRepository
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort

class TripbookPreferencesUseCase(private val preferences: TripbookPreferencesRepository) {

    /** Nothing is filtered, and the places are in the order that was left. */
    fun startingFilter() = PlaceFilter(sort = preferences.sort, isAscending = preferences.isAscending)

    fun saveOrder(sort: PlaceSort, isAscending: Boolean) {
        preferences.sort = sort
        preferences.isAscending = isAscending
    }

    var areCollectionsInGrid: Boolean by preferences::areCollectionsInGrid
}
