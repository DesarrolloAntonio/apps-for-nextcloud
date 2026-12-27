package com.desarrollodroide.nextcloudapps.e2e.tripbook

import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_COLORS
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_ICONS
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every change the app can make, against a real server: it takes them all as they are. Each test ends the same way,
 * with the database of the device made again from the server, which has to be equal to the one there was.
 */
class TripbookContractE2ETest : TripbookE2EBase() {

    override fun tearDown() {
        runCatching { TripbookFixture.deleteFolder() }
        super.tearDown()
    }

    private fun assertTheServerHasTheSame() {
        TripbookFixture.sync()
        TripbookFixture.sync()
        assertEquals("the server does not take it", emptyList<Any>(), TripbookFixture.attention())
        assertEquals("something did not go up", 0, TripbookFixture.pending())
        val here = TripbookFixture.ofTheTests()
        TripbookFixture.forgetEverythingHere()
        assertEquals(0, TripbookFixture.ofTheTests().let { it.first.size + it.second.size })
        TripbookFixture.sync()
        assertEquals(here, TripbookFixture.ofTheTests())
    }

    @Test
    fun everyChangeOfAPlaceIsTaken() {
        val lakes = TripbookFixture.createCollection("QA_Lakes")
        val old = TripbookFixture.createCollection("QA_Old")
        val huts = TripbookFixture.createCategory("QA_Huts", "tent", "green")
        val gone = TripbookFixture.createCategory("QA_Gone", "ski", "blue")
        val id = TripbookFixture.createPlace(
            PlaceDraft(
                name = "QA_Hut", category = huts, collectionIds = listOf(lakes, old), link = "https://example.com"
            )
        )
        val plain = TripbookFixture.createPlace(PlaceDraft(name = "QA_Plain", category = gone))
        val (first, second) = List(2) {
            TripbookFixture.edit { addPlacePhoto(it, id, TripbookFixture.image(), "image/jpeg") }
        }
        TripbookFixture.sync()

        TripbookFixture.edit { setPlaceDescription(it, id, "Notes\n- [x] boots", before = "") }
        TripbookFixture.edit { ratePlace(it, id, 5) }
        TripbookFixture.edit { setPlaceStatus(it, id, PlaceStatus.VISITED) }
        TripbookFixture.edit { setPhotoCaption(it, second, "The door", before = "") }
        TripbookFixture.edit { setPlaceCover(it, id, second) }
        TripbookFixture.edit { deletePlacePhoto(it, first) }
        val renamed = PlaceCollection(id = lakes, name = "QA_Lakes and huts", description = "All")
        TripbookFixture.edit { saveCollection(it, renamed) }
        TripbookFixture.edit { deleteCollection(it, old) }
        TripbookFixture.edit { deleteCategory(it, gone) }
        val before = TripbookFixture.place(id).toDraft()
        val after = before.copy(
            name = "QA_Hut above", link = "", tags = listOf("hut", "snow"), latitude = 47.1, longitude = 12.7
        )
        TripbookFixture.edit { savePlace(it, after, before) }

        assertTheServerHasTheSame()
        val item = TripbookFixture.place(id)
        assertEquals("QA_Hut above" to listOf("hut", "snow"), item.place.name to item.place.tags)
        assertEquals("the link is taken away", "", item.place.link.orEmpty())
        assertEquals(PlaceStatus.VISITED to 5, item.place.status to item.place.rating)
        assertEquals("Notes\n- [x] boots", item.place.description)
        assertEquals(huts to 47.1, item.place.category to item.place.latitude)
        assertEquals(listOf(second to "The door"), item.photos.map { it.id to it.caption })
        assertEquals(second, item.place.coverPhotoId)
        assertEquals(listOf(lakes), item.collectionIds)
        assertEquals("general", TripbookFixture.place(plain).place.category)
    }

    @Test
    fun theServerKnowsEveryIconAndColourThatIsOffered() {
        val colors = CATEGORY_COLORS.keys.toList()
        val looks = CATEGORY_ICONS.keys.mapIndexed { index, icon -> icon to colors[index % colors.size] }
        looks.forEach { (icon, color) -> TripbookFixture.createCategory("QA_$icon", icon, color) }
        TripbookFixture.sync()
        assertEquals("the server does not take it", emptyList<Any>(), TripbookFixture.attention())
        TripbookFixture.forgetEverythingHere()
        TripbookFixture.sync()
        val back = TripbookFixture.library().categories.filter { it.name.startsWith("QA_") }.map { it.icon to it.color }
        assertEquals(looks.toSet(), back.toSet())
    }

    @Test
    fun everyChangeOfATripIsTaken() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS)
        val trip = TripbookFixture.createTrip("QA_Whole trip", "2026-07-10", "2026-07-12")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        val (castle, town) = TripbookFixture.trip(trip).stops.map { it.id }
        val photos = TripbookFixture.trip(trip).stops.first().photos.map { it.id }
        val lunch = TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-12", name = "Lunch"))
        val lake = TripbookFixture.createStop(
            StopDraft(tripId = trip, date = "2026-07-12", name = "Lake", note = "Swim")
        )
        val extra = TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-12", name = "Extra"))
        TripbookFixture.sync()

        TripbookFixture.edit { setTripNotes(it, trip, "Bring boots", before = "") }
        TripbookFixture.edit { setDayNote(it, trip, "2026-07-10", "Ferry", before = "") }
        TripbookFixture.edit { setDayNote(it, trip, "2026-07-12", "Rest", before = "") }
        TripbookFixture.edit { setTripCover(it, trip, photos[1]) }
        TripbookFixture.edit { movePhoto(it, photos[2], town) }
        TripbookFixture.edit { movePhoto(it, photos[3], null) }
        TripbookFixture.edit { setPhotoHidden(it, photos[4], true) }
        TripbookFixture.edit { orderStops(it, listOf(lake, lunch, extra)) }
        TripbookFixture.edit { deleteStop(it, extra) }

        assertTheServerHasTheSame()
        val now = TripbookFixture.trip(trip)
        assertEquals("Bring boots" to photos[1], now.trip.notes to now.trip.coverPhotoId)
        assertEquals(listOf("Ferry", "", "Rest"), now.days.map { it.note.orEmpty() })
        assertEquals(listOf(castle, town, lake, lunch), now.stops.map { it.id })
        assertEquals("one moved, one loose and one hidden", photos.take(2), now.stops.first().photos.map { it.id })
        assertTrue(photos[2] in now.stops[1].photos.map { it.id })
        assertEquals(listOf(photos[4]), now.hiddenPhotos.map { it.id })
    }

    /** The server does both on its own, every few minutes. */
    @Test
    fun theServerWorksOutTheDriveAndFillsInAPlace() {
        val home = TripbookFixture.home()
        try {
            TripbookFixture.setHome(HomePoint(47.8095, 13.0550, "Salzburg"))
            val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Drive", latitude = 47.5622, longitude = 13.6493))
            val filling = TripbookFixture.online { startAutofill("Hallstatt") }
            waitFor("the drive from home", BY_ITSELF) {
                TripbookFixture.sync()
                TripbookFixture.place(id).travel?.durationS != null
            }
            val travel = checkNotNull(TripbookFixture.place(id).travel)
            assertTrue("it is an hour and something: $travel", travel.durationS in 2_700..7_200)
            waitFor("the place is filled in", BY_ITSELF) {
                TripbookFixture.online { autofill(filling) }.status != AutofillStatus.RUNNING
            }
            val draft = TripbookFixture.online { autofill(filling) }.draft
            assertNotNull("there is nothing in it", draft)
            assertTrue("it is another place: $draft", "Hallstatt" in draft!!.name && draft.latitude!!.toInt() == 47)
        } finally {
            TripbookFixture.setHome(home)
        }
    }

    private companion object {
        const val BY_ITSELF = 12 * 60_000L
    }
}
