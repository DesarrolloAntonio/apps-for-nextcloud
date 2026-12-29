package com.desarrollodroide.nextcloudapps.feature.tripbook.navigation

object TripbookRoutes {
    internal const val PLACE_ID = "placeId"
    internal const val TRIP_ID = "tripId"
    internal const val STOP_ID = "stopId"

    const val GRAPH = "tripbook_graph"
    const val MAIN = "tripbook_main"
    const val PLACE = "tripbook_place/{$PLACE_ID}"
    const val PLACE_FORM = "tripbook_place_form?$PLACE_ID={$PLACE_ID}&$STOP_ID={$STOP_ID}"

    const val TRIP = "tripbook_trip/{$TRIP_ID}"
    const val SETTINGS = "tripbook_settings"

    fun trip(tripId: String) = "tripbook_trip/$tripId"

    fun place(placeId: String) = "tripbook_place/$placeId"

    /** Without an id it is the form of a new place, that can be made from a stop. */
    fun placeForm(placeId: String?, fromStopId: String? = null) = when {
        placeId != null -> "tripbook_place_form?$PLACE_ID=$placeId"
        fromStopId != null -> "tripbook_place_form?$STOP_ID=$fromStopId"
        else -> "tripbook_place_form"
    }
}
