package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlin.test.assertFailsWith
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.model.tripbook.RouteLeg
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.toggleTaskAt
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookThing
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookCapabilities
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the screens see and do, all the way to the server and back. */
class TripbookRepositoryTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = syncManager(server)

    private fun syncManager(api: TripbookApi) =
        TripbookSyncManager(api, store, dao, PlacePhotoUploader(api, store, dao, files))

    private suspend fun library() = repository.observeLibrary(account).first()
    private suspend fun trips() = repository.observeTrips(account).first()
    private suspend fun attention() = sync.observeAttention(account).first()
    private suspend fun syncNow() = assertEquals(TripbookAvailability.AVAILABLE, sync.sync(account).getOrThrow())

    /** The second one is touched before the screen has drawn the first one. */
    @Test
    fun `two boxes touched one after the other are both ticked`() = runTest {
        val notes = "To pack:\n- [ ] Tickets\n- [ ] Passport"
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        repository.setTripNotes(account, trip, notes, before = "")
        val place = repository.savePlace(account, PlaceDraft(name = "Bled", description = notes))

        repository.setTripNotes(account, trip, toggleTaskAt(notes, 1), before = notes)
        repository.setTripNotes(account, trip, toggleTaskAt(notes, 2), before = notes)
        repository.setPlaceDescription(account, place, toggleTaskAt(notes, 2), before = notes)
        repository.setPlaceDescription(account, place, toggleTaskAt(notes, 1), before = notes)

        val both = "To pack:\n- [x] Tickets\n- [x] Passport"
        assertEquals(both to both, trips().single().trip.notes to library().places.single().place.description)
    }

    @Test
    fun `the same box touched twice in a row is ticked once and what is written is not taken for a box`() = runTest {
        val notes = "- [ ] Tickets\n- [ ] Passport"
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        repository.setTripNotes(account, trip, notes, before = "")

        repeat(2) { repository.setTripNotes(account, trip, toggleTaskAt(notes, 0), before = notes) }
        assertEquals("- [x] Tickets\n- [ ] Passport", trips().single().trip.notes)

        repository.setTripNotes(account, trip, "- [ ] Tickets\nNothing else", before = notes)
        assertEquals("- [ ] Tickets\nNothing else", trips().single().trip.notes)
    }

    @Test
    fun `a place is saved with its collections and comes back the same`() = runTest {
        val lakes = repository.saveCollection(account, PlaceCollection(name = "Lakes"))
        val old = repository.saveCollection(account, PlaceCollection(name = "Castles"))
        val draft = PlaceDraft(
            name = "Hallstatt", description = "By the lake", latitude = 47.56221234567, longitude = 13.6493,
            locationText = "Austria", category = "place", status = PlaceStatus.VISITED, rating = 5,
            link = "https://hallstatt.net", tags = listOf("lake", "village"), collectionIds = listOf(lakes)
        )
        val id = repository.savePlace(account, draft)
        syncNow()

        val item = library().places.single()
        assertEquals(draft.copy(id = id, latitude = 47.5622123), item.toDraft())
        assertEquals(listOf("Castles" to 0, "Lakes" to 1), library().collections.map { it.collection.name to it.placeCount })

        repository.savePlace(account, item.toDraft().copy(collectionIds = listOf(old), description = ""))
        syncNow()
        assertEquals(listOf(old), library().places.single().collectionIds)
        assertNull(library().places.single().place.description)
        assertEquals(1, server.rows.values.count { it.type == TripbookType.MEMBERSHIP && !it.deleted })
    }

    @Test
    fun `an empty library is not the same as one that has not arrived`() = runTest {
        assertFalse(library().isLoaded)
        syncNow()
        assertTrue(library().isLoaded)
    }

    @Test
    fun `a place whose category is gone is a general one`() = runTest {
        val food = repository.saveCategory(account, PlaceCategory(name = "Food", icon = "food", color = "red"))
        repository.savePlace(account, PlaceDraft(name = "Bar", category = food))
        assertEquals("Food", library().places.single().category.custom?.name)
        repository.deleteCategory(account, food)
        assertEquals("general", library().places.single().category.key)
        syncNow()
        assertEquals("general", library().places.single().category.key)
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `a row the app cannot read does not take the others with it and is kept`() = runTest {
        server.add(TripbookType.PLACE, uuidV7(), "name" to JsonPrimitive("Good"))
        val odd = uuidV7()
        server.add(TripbookType.PLACE, odd, "name" to JsonPrimitive("Odd"), "tags" to JsonPrimitive("not a list"))
        syncNow()
        assertEquals(listOf("Good"), library().places.map { it.place.name })
        assertNotNull(store.data.value.rows[TripbookType.PLACE to odd])
    }

    @Test
    fun `a stop at a saved place visits it and undoing it does not say it was not there`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled", latitude = 46.36, longitude = 14.09))
        val trip = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-11"))
        val stop = repository.saveStop(account, StopDraft(tripId = trip, placeId = place, date = "2026-07-11"))
        syncNow()

        assertTrue(library().places.single().place.isVisited)
        val shown = trips().single().stops.single()
        assertEquals("Bled" to 46.36, shown.place?.name to shown.position?.latitude)

        repository.saveStop(account, StopDraft(id = stop, tripId = trip, name = "Lake", date = "2026-07-11"))
        syncNow()
        val row = assertNotNull(server.row(TripbookType.STOP, stop))
        assertNull(row.string("match"))
        assertNull(row.string("placeId"))
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `the note of a day does not touch the other days`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-11"))
        repository.setDayNote(account, trip, "2026-07-10", "first", "")
        repository.setDayNote(account, trip, "2026-07-11", "second", "")
        syncNow()
        repository.setDayNote(account, trip, "2026-07-10", "", "first")
        syncNow()
        assertEquals(listOf(null, "second"), trips().single().days.map { it.note })
    }

    @Test
    fun `the way by road is kept until the stops are others`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        val stops = listOf(47.0 to "2026-07-10", 46.0 to "2026-07-11").map { (latitude, date) ->
            repository.saveStop(account, StopDraft(tripId = trip, latitude = latitude, longitude = 10.0, date = date))
        }
        assertTrue(trips().single().figures.isEstimate)
        server.routes[trip] = TripRoute(130_000, legs = listOf(RouteLeg(stops[0], stops[1], "road", 130_000, 5_400)))
        repository.refreshRoute(account, trip)
        assertEquals(130_000 to false, trips().single().figures.let { it.distanceM to it.isEstimate })
        assertEquals(5_400, trips().single().legs.single().durationS)

        server.routes.clear()
        assertFailsWith<HttpException> { repository.refreshRoute(account, trip) }
        assertEquals(130_000, trips().single().figures.distanceM, "without a connection the last one is still good")

        repository.saveStop(account, StopDraft(tripId = trip, latitude = 45.0, longitude = 10.0, date = "2026-07-12"))
        assertTrue(trips().single().figures.isEstimate, "it says nothing of the way to the new stop")
    }

    @Test
    fun `the user is asked with both texts and can keep them`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled", description = "base"))
        syncNow()
        repository.savePlace(account, library().places.single().toDraft().copy(description = "mine"))
        server.edit(TripbookType.PLACE, id, "description" to JsonPrimitive("theirs"))
        syncNow()

        val question = attention().single()
        assertEquals(AttentionKind.CONFLICT to "Bled", question.kind to question.name)
        assertEquals("mine" to "theirs", question.fields.single().let { it.mine to it.server })
        assertTrue(question.canKeepBoth)
        assertEquals(1, sync.observePendingSyncCount(account).first())

        sync.answer(account, question, AttentionAnswer.BOTH)
        syncNow()
        assertEquals("theirs\n\nmine", library().places.single().place.description)
        assertEquals(0, sync.observePendingSyncCount(account).first())
    }

    @Test
    fun `two names cannot be kept together`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        syncNow()
        repository.savePlace(account, library().places.single().toDraft().copy(name = "Lake Bled"))
        server.edit(TripbookType.PLACE, id, "name" to JsonPrimitive("Bled, Slovenia"))
        syncNow()
        assertFalse(attention().single().canKeepBoth)
    }

    @Test
    fun `a trip deleted elsewhere asks once for all that was in it`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Prague", startDate = "2027-03-12", endDate = "2027-03-14"))
        syncNow()
        server.delete(TripbookType.TRIP, trip)
        repository.saveStop(account, StopDraft(tripId = trip, name = "Castle", date = "2027-03-12"))
        repository.setTripNotes(account, trip, "take the train", "")
        syncNow()

        val question = attention().single()
        assertEquals(Triple(AttentionKind.DELETED_ELSEWHERE, TripbookThing.TRIP, "Prague"), Triple(question.kind, question.thing, question.name))
        assertTrue(trips().isEmpty())

        val again = sync.answer(account, question, AttentionAnswer.CREATE_AGAIN)
        syncNow()
        val back = trips().single()
        assertEquals(again, back.trip.id)
        assertEquals("take the train" to "Castle", back.trip.notes to back.stops.single().stop.name)
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `discarding a trip that was deleted elsewhere leaves nothing pending`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Prague"))
        syncNow()
        server.delete(TripbookType.TRIP, trip)
        repository.saveStop(account, StopDraft(tripId = trip, name = "Castle"))
        repository.saveStop(account, StopDraft(tripId = trip, name = "Bridge"))
        syncNow()
        sync.answer(account, attention().single(), AttentionAnswer.DISCARD)
        assertEquals(0, sync.observePendingSyncCount(account).first())
        assertTrue(store.data.value.rows.keys.none { it.first == TripbookType.STOP || it.first == TripbookType.TRIP })
    }

    @Test
    fun `a server without Tripbook is told apart from one that does not answer`() = runTest {
        fun with(capabilities: () -> TripbookCapabilities?) = syncManager(object : TripbookApi by server {
            override suspend fun capabilities() = capabilities()
        })
        assertEquals(TripbookAvailability.NOT_INSTALLED, with { null }.sync(account).getOrThrow())
        assertEquals(TripbookAvailability.SERVER_TOO_OLD, with { TripbookCapabilities("1.0", 1, false) }.sync(account).getOrThrow())
        assertEquals(TripbookAvailability.APP_TOO_OLD, with { TripbookCapabilities("2.0", 2, true) }.sync(account).getOrThrow())
        assertTrue(with { throw IllegalStateException("no network") }.sync(account).isFailure)
    }

    @Test
    fun `without anything to upload the server is not even asked`() = runTest {
        assertEquals(0, sync.pushPending(account).getOrThrow())
        assertTrue(server.received.isEmpty())
        repository.savePlace(account, PlaceDraft(name = "Bled"))
        assertEquals(1, sync.pushPending(account).getOrThrow())
    }
}
