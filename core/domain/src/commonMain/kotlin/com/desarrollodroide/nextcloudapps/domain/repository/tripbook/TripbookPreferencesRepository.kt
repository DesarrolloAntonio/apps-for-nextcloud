package com.desarrollodroide.nextcloudapps.domain.repository.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort

/** How Tripbook is looked at on this device. It does not go to the server. */
interface TripbookPreferencesRepository {
    var sort: PlaceSort
    var isAscending: Boolean
    var areCollectionsInGrid: Boolean
}
