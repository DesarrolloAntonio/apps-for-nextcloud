package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTravel
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaceFilteringTest {

    private fun item(
        name: String,
        minutes: Int? = null,
        rating: Int? = null,
        visited: Boolean = false,
        tags: List<String> = emptyList(),
        text: String? = null,
        collections: List<String> = emptyList(),
        updated: String = "",
        category: CategoryLook = CategoryLook(BuiltInCategory.GENERAL, null),
    ) = PlaceItem(
        place = Place(
            id = name, name = name, rating = rating, tags = tags, locationText = text, updatedAt = updated,
            status = if (visited) PlaceStatus.VISITED else PlaceStatus.PLANNED
        ),
        travel = minutes?.let { PlaceTravel(name, it * 60, it * 1000, "ok") },
        collectionIds = collections,
        category = category
    )

    private fun List<PlaceItem>.names(filter: PlaceFilter) = matching(filter).map { it.id }

    @Test
    fun `the search does not care about case or accents and looks in the location too`() {
        val places = listOf(item("Ávila"), item("Bled", text = "Eslovenia, región de Alta Carniola"), item("Roma"))
        assertEquals(listOf("Ávila"), places.names(PlaceFilter(query = "avila")))
        assertEquals(listOf("Ávila"), places.names(PlaceFilter(query = " ÁVI ")))
        assertEquals(listOf("Bled"), places.names(PlaceFilter(query = "region")))
    }

    @Test
    fun `places without a drive time go last and never pass its filter`() {
        val pending = item("Pending").copy(travel = PlaceTravel("Pending", null, null, "pending"))
        val places = listOf(pending, item("Far", minutes = 300), item("Unknown"), item("Near", minutes = 80))
        assertEquals(listOf("Near", "Far", "Pending", "Unknown"), places.names(PlaceFilter()))
        assertEquals(listOf("Near"), places.names(PlaceFilter(maxDriveMinutes = 180)))
        assertEquals(listOf("Near"), places.names(PlaceFilter(maxDriveMinutes = 80)), "the limit itself passes")
    }

    @Test
    fun `the other way round what has no value still goes last`() {
        val places = listOf(
            item("None"), item("Near", minutes = 10, rating = 3), item("Far", minutes = 90, rating = 5), item("Mid", minutes = 40)
        )
        fun names(sort: PlaceSort, isAscending: Boolean) = places.names(PlaceFilter(sort = sort, isAscending = isAscending))
        assertEquals(listOf("Far", "Mid", "Near", "None"), names(PlaceSort.DRIVE_TIME, isAscending = false))
        assertEquals(listOf("Near", "Far", "Mid", "None"), names(PlaceSort.RATING, isAscending = true))
        assertEquals(listOf("None", "Near", "Mid", "Far"), names(PlaceSort.NAME, isAscending = false))
    }

    @Test
    fun `each order starts the way it is usually wanted`() {
        assertEquals(
            mapOf(PlaceSort.NAME to true, PlaceSort.UPDATED to false, PlaceSort.RATING to false, PlaceSort.DRIVE_TIME to true),
            PlaceSort.entries.associateWith { PlaceFilter(sort = it).isAscending }
        )
    }

    @Test
    fun `a tag finds the places that have it written in another way`() {
        val places = listOf(
            item("A", tags = listOf("Pueblo bonito")), item("B", tags = listOf("pueblo-bonito")), item("C", tags = listOf("pueblo"))
        )
        assertEquals(listOf("A", "B"), places.names(PlaceFilter(tags = setOf("pueblobonito"))))
    }

    @Test
    fun `an unrated place never passes a minimum rating and goes last`() {
        val places = listOf(item("None"), item("Three", rating = 3), item("Five", rating = 5))
        assertEquals(listOf("Five", "Three", "None"), places.names(PlaceFilter(sort = PlaceSort.RATING)))
        assertEquals(listOf("Five"), places.names(PlaceFilter(minRating = 4)))
        assertEquals(listOf("Five", "Three"), places.names(PlaceFilter(minRating = 1, sort = PlaceSort.RATING)))
    }

    @Test
    fun `filters add up and several categories are any of them`() {
        val hotel = CategoryLook(BuiltInCategory.HOTEL, null)
        val food = CategoryLook(null, PlaceCategory(id = "id-food", name = "Food"))
        val places = listOf(
            item("A", category = hotel, visited = true),
            item("B", category = food, tags = listOf("Lake")),
            item("C", category = food, visited = true, collections = listOf("c1")),
            item("D")
        )
        val sort = PlaceSort.NAME
        assertEquals(listOf("A", "B", "C"), places.names(PlaceFilter(categories = setOf("hotel", "id-food"), sort = sort)))
        assertEquals(listOf("A", "C"), places.names(PlaceFilter(categories = setOf("hotel", "id-food"), status = PlaceStatus.VISITED, sort = sort)))
        assertEquals(listOf("C"), places.names(PlaceFilter(collectionId = "c1", sort = sort)))
        assertEquals(listOf("B"), places.names(PlaceFilter(tags = setOf("lake"), sort = sort)))
    }

    @Test
    fun `the names sort as a person reads them`() {
        val places = listOf(item("Zaragoza"), item("ávila"), item("Bled"), item("Ámsterdam"))
        assertEquals(listOf("Ámsterdam", "ávila", "Bled", "Zaragoza"), places.names(PlaceFilter(sort = PlaceSort.NAME)))
    }

    @Test
    fun `the last changed goes first`() {
        val places = listOf(item("Old", updated = "2026-01-01T00:00:00+00:00"), item("New", updated = "2026-12-01T00:00:00+00:00"))
        assertEquals(listOf("New", "Old"), places.names(PlaceFilter(sort = PlaceSort.UPDATED)))
    }
}
