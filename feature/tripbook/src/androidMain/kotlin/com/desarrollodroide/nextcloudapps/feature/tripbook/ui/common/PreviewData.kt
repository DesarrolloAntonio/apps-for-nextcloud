package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.buildTrip
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.toItem
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTravel
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip

/** What the previews show. */
internal object PreviewData {

    val visited = PlaceItem(
        place = Place(
            id = "hallstatt", name = "Hallstatt", description = "By the **lake**.\n\n- [x] Boat\n- [ ] Salt mine",
            latitude = 47.5622, longitude = 13.6493, locationText = "Austria", category = BuiltInCategory.PLACE.key,
            status = PlaceStatus.VISITED, rating = 5, link = "https://hallstatt.net", tags = listOf("lake", "village")
        ),
        travel = PlaceTravel("hallstatt", durationS = 9_000, distanceM = 210_000, status = "ok"),
        collectionIds = listOf("lakes"),
        category = CategoryLook(BuiltInCategory.PLACE, null)
    )

    val planned = PlaceItem(
        place = Place(
            id = "bled", name = "Bled", latitude = 46.3683, longitude = 14.1146, locationText = "Slovenia",
            category = BuiltInCategory.ROUTE.key
        ),
        category = CategoryLook(BuiltInCategory.ROUTE, null)
    )

    val trip = buildTrip(
        trip = Trip("alps", "Alps", startDate = "2026-07-10", endDate = "2026-07-12", notes = "Book the ferry."),
        stops = listOf(
            Stop("1", "alps", "Hallstatt", "hallstatt", Stop.MATCH_CONFIRMED, date = "2026-07-10"),
            Stop("2", "alps", "Bled", date = "2026-07-11", latitude = 46.3683, longitude = 14.1146)
        ),
        photos = emptyList(),
        places = listOf(visited.place, planned.place),
        matchRadiusM = 300,
        isShared = true
    )

    val state = TripbookUiState(
        isLoading = false,
        isRead = true,
        library = PlaceLibrary(
            places = listOf(visited, planned),
            collections = listOf(CollectionItem(PlaceCollection("lakes", "Lakes"), placeCount = 1)),
            isLoaded = true
        ),
        places = listOf(visited, planned),
        nextAdventures = listOf(planned),
        allTrips = listOf(trip),
        trips = listOf(trip.toItem()),
        pendingCount = 2
    )
}
