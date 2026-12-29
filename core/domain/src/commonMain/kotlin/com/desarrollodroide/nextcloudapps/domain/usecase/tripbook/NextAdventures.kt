package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import kotlin.random.Random

/** How many covers are shown in turn. */
private const val MAX_ADVENTURES = 5

/**
 * Some places still to be visited that have a photo, to show their covers in turn. The ones that were already [shown]
 * stay, in the same order: a change in the library does not take away what the user is looking at. The others are drawn
 * by lot.
 */
fun List<PlaceItem>.nextAdventures(shown: List<String>, random: Random = Random): List<PlaceItem> {
    val candidates = filter { !it.place.isVisited && it.cover != null }
    val kept = shown.mapNotNull { id -> candidates.firstOrNull { it.id == id } }
    return (kept + candidates.filter { it.id !in shown }.shuffled(random)).take(MAX_ADVENTURES)
}
