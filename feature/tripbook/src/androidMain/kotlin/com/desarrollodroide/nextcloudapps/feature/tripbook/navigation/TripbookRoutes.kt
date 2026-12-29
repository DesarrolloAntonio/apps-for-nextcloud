package com.desarrollodroide.nextcloudapps.feature.tripbook.navigation

object TripbookRoutes {
    internal const val PLACE_ID = "placeId"
    internal const val TRIP_ID = "tripId"

    const val GRAPH = "tripbook_graph"
    const val MAIN = "tripbook_main"
    const val PLACE = "tripbook_place/{$PLACE_ID}"
    const val PLACE_FORM = "tripbook_place_form?$PLACE_ID={$PLACE_ID}"

    const val TRIP = "tripbook_trip/{$TRIP_ID}"
    const val SETTINGS = "tripbook_settings"

    fun trip(tripId: String) = "tripbook_trip/$tripId"

    fun place(placeId: String) = "tripbook_place/$placeId"

    /** Without an id it is the form of a new place. */
    fun placeForm(placeId: String?) = if (placeId == null) "tripbook_place_form" else "tripbook_place_form?$PLACE_ID=$placeId"
}
