package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toPlaceDraft
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What happens with what the user is writing when the same thing changes somewhere else. */
class TripbookFormsTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = manager(server)

    private fun manager(api: TripbookApi) = TripbookSyncManager(api, store, dao, PlacePhotoUploader(api, store, dao, files))
    private suspend fun syncNow() = sync.sync(account).getOrThrow()
    private suspend fun place() = repository.observeLibrary(account).first().places.single()
    private suspend fun trip() = repository.observeTrips(account).first().single()
    private suspend fun attention() = sync.observeAttention(account).first()
    private suspend fun pending() = sync.observePendingSyncCount(account).first()

    // ==================== Forms ====================

    @Test
    fun `saving a form does not put back what changed on the web while it was open`() = runTest {
        val lakes = repository.saveCollection(account, PlaceCollection(name = "Lakes"))
        val castles = repository.saveCollection(account, PlaceCollection(name = "Castles"))
        val id = repository.savePlace(account, PlaceDraft(name = "Bled", tags = listOf("lake"), collectionIds = listOf(lakes)))
        syncNow()
        val opened = place().toDraft()
        server.edit(TripbookType.PLACE, id, "link" to JsonPrimitive("https://bled.si"), "status" to JsonPrimitive("visited"))
        server.add(TripbookType.MEMBERSHIP, uuidV7(), "placeId" to JsonPrimitive(id), "collectionId" to JsonPrimitive(castles))
        syncNow()

        repository.savePlace(account, opened.copy(rating = 5), opened)
        syncNow()

        val saved = place()
        assertEquals(Triple(5, "https://bled.si", PlaceStatus.VISITED), Triple(saved.place.rating, saved.place.link, saved.place.status))
        assertEquals(setOf(lakes, castles), saved.collectionIds.toSet())
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `the same text changed on both sides while the form was open is asked`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled", description = "base", tags = listOf("lake")))
        syncNow()
        val opened = place().toDraft()
        server.edit(
            TripbookType.PLACE, id, "description" to JsonPrimitive("theirs"),
            "tags" to JsonArray(listOf(JsonPrimitive("lake"), JsonPrimitive("web")))
        )
        syncNow()
        repository.savePlace(account, opened.copy(description = "mine", tags = listOf("lake", "phone")), opened)
        assertEquals("mine", place().place.description, "the user sees what they wrote")
        syncNow()
        assertEquals("theirs", server.row(TripbookType.PLACE, id)?.string("description"), "nothing is decided for them")
        assertEquals(listOf("lake", "web", "phone"), place().place.tags)
        sync.answer(account, attention().single(), AttentionAnswer.MINE)
        syncNow()
        assertEquals("mine", server.row(TripbookType.PLACE, id)?.string("description"))
    }

    @Test
    fun `a place that was deleted while its form was open is made again`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        syncNow()
        val opened = place().toDraft()
        server.delete(TripbookType.PLACE, id)
        syncNow()
        val again = repository.savePlace(account, opened.copy(description = "written meanwhile"), opened)
        syncNow()
        assertNotEquals(id, again)
        assertEquals("written meanwhile", place().place.description)
    }

    @Test
    fun `writing in a trip that is gone is told`() = runTest {
        val id = repository.saveTrip(account, TripDraft(name = "Alps"))
        syncNow()
        server.delete(TripbookType.TRIP, id)
        syncNow()
        assertFailsWith<NotPossibleException> { repository.setTripNotes(account, id, "notes", "") }
        assertFailsWith<NotPossibleException> { repository.setDayNote(account, id, "2026-07-10", "note", "") }
        assertFailsWith<NotPossibleException> { repository.saveTrip(account, TripDraft(id, "New name"), TripDraft(id, "Alps")) }
        assertFailsWith<NotPossibleException> { repository.saveStop(account, StopDraft(tripId = id, name = "Bled")) }
        assertEquals(0, pending())
    }

    @Test
    fun `changing a date takes the other one as it is now and not as it was in the form`() = runTest {
        val id = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-12"))
        syncNow()
        val opened = TripDraft(id, "Alps", "2026-07-10", "2026-07-12")
        server.edit(TripbookType.TRIP, id, "endDate" to JsonPrimitive("2026-07-20"))
        syncNow()
        repository.saveTrip(account, opened.copy(startDate = "2026-07-09"), opened)
        syncNow()
        assertEquals("2026-07-09" to "2026-07-20", trip().trip.let { it.startDate to it.endDate })
    }

    @Test
    fun `a stop that was deleted while its form was open is made again with its place`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        val trip = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10"))
        val before = StopDraft(tripId = trip, placeId = place, date = "2026-07-10")
        val stop = repository.saveStop(account, before)
        syncNow()
        server.delete(TripbookType.STOP, stop)
        syncNow()
        repository.saveStop(account, before.copy(id = stop, note = "rain"), before.copy(id = stop))
        assertEquals("rain" to place, trip().stops.single().stop.let { it.note to it.placeId })
    }

    @Test
    fun `renaming a collection does not put back its old description`() = runTest {
        val id = repository.saveCollection(account, PlaceCollection(name = "Lakes", description = "old"))
        syncNow()
        val opened = repository.observeLibrary(account).first().collections.single().collection
        server.edit(TripbookType.COLLECTION, id, "description" to JsonPrimitive("from the web"))
        syncNow()
        repository.saveCollection(account, opened.copy(name = "Alpine lakes"), opened)
        syncNow()
        val saved = server.row(TripbookType.COLLECTION, id)
        assertEquals("Alpine lakes" to "from the web", saved?.string("name") to saved?.string("description"))
    }

    @Test
    fun `editing the note of a stop does not visit its place again`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        val trip = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10"))
        val before = StopDraft(tripId = trip, placeId = place, date = "2026-07-10")
        val stop = repository.saveStop(account, before)
        repository.setPlaceStatus(account, place, PlaceStatus.PLANNED)
        repository.saveStop(account, before.copy(id = stop, note = "rain"), before.copy(id = stop))
        assertEquals(PlaceStatus.PLANNED, place().place.status)
        assertEquals("rain" to place, trip().stops.single().stop.let { it.note to it.placeId })
    }

    @Test
    fun `a tag changes its name in every place however it is written there`() = runTest {
        suspend fun tags() = repository.observeLibrary(account).first().places.sortedBy { it.place.name }.map { it.place.tags }
        repository.savePlace(account, PlaceDraft(name = "A", tags = listOf("pueblo-bonito", "lago")))
        repository.savePlace(account, PlaceDraft(name = "B", tags = listOf("mar", "Pueblo bonito", "villa")))
        repository.savePlace(account, PlaceDraft(name = "C", tags = listOf("mar")))
        syncNow()
        repository.changeTag(account, "pueblobonito", "villa")
        assertEquals(1, pending() - 1, "the one without the tag is not touched")
        assertEquals(listOf(listOf("villa", "lago"), listOf("mar", "villa"), listOf("mar")), tags())
        syncNow()
        repository.changeTag(account, "mar", null)
        syncNow()
        assertEquals(listOf(listOf("villa", "lago"), listOf("villa"), emptyList()), tags())
    }

    @Test
    fun `a place goes in and out of a collection without its form`() = runTest {
        val lakes = repository.saveCollection(account, PlaceCollection(name = "Lakes"))
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        repeat(2) { repository.setInCollection(account, id, lakes, isIn = true) }
        assertEquals(listOf(lakes), place().collectionIds, "twice is not two rows")
        syncNow()
        assertEquals(1, server.rows.values.count { it.type == TripbookType.MEMBERSHIP && !it.deleted })
        repository.setInCollection(account, id, lakes, isIn = false)
        syncNow()
        assertEquals(emptyList(), place().collectionIds)
        assertEquals(0, server.rows.values.count { it.type == TripbookType.MEMBERSHIP && !it.deleted })
    }

    // ==================== A stop and its place ====================

    private suspend fun stopInATrip(): String {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10"))
        return repository.saveStop(account, StopDraft(tripId = trip, name = "By the lake", date = "2026-07-10"))
    }

    @Test
    fun `a place made from a stop is the place of the stop`() = runTest {
        val stop = stopInATrip()
        syncNow()
        // Whatever the form says, the stop was there.
        val draft = trip().stops.single().toPlaceDraft().copy(name = "Bled", status = PlaceStatus.PLANNED)
        val place = repository.savePlace(account, draft)
        assertEquals(place, trip().stops.single().place?.id)
        assertEquals(PlaceStatus.VISITED, place().place.status)

        syncNow()
        val row = server.row(TripbookType.STOP, stop)
        assertEquals(place to "confirmed", row?.string("placeId") to row?.string("match"))
        assertEquals("visited", server.row(TripbookType.PLACE, place)?.string("status"))
    }

    @Test
    fun `a place made from a stop that is gone is saved all the same`() = runTest {
        val stop = stopInATrip()
        val draft = trip().stops.single().toPlaceDraft()
        repository.deleteStop(account, stop)
        repository.savePlace(account, draft)
        assertEquals("By the lake", place().place.name)
        syncNow()
        assertEquals(0, pending())
    }

    @Test
    fun `what was said of the place of a stop can be taken back`() = runTest {
        val stop = stopInATrip()
        val place = repository.savePlace(account, trip().stops.single().toPlaceDraft())
        repository.forgetStopPlace(account, stop)
        assertEquals(null to null, trip().stops.single().stop.let { it.placeId to it.match })
        repository.answerSuggestion(account, stop, place, wasThere = false)
        syncNow()
        repository.forgetStopPlace(account, stop)
        syncNow()
        assertEquals(null, server.row(TripbookType.STOP, stop)?.string("match"))
        assertEquals("visited", server.row(TripbookType.PLACE, place)?.string("status"), "the place is not touched")
    }

    // ==================== The notes of the days ====================

    /** A trip whose note of the 10th has changed here and on the server. */
    private suspend fun tripWithAClash(): String {
        val id = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-12"))
        repository.setDayNote(account, id, "2026-07-10", "base", "")
        syncNow()
        repository.setDayNote(account, id, "2026-07-10", "mine", "base")
        server.edit(TripbookType.TRIP, id, "dayNotes" to JsonObject(mapOf("2026-07-10" to JsonPrimitive("theirs"))))
        syncNow()
        assertEquals(1, attention().size)
        return id
    }

    private fun notesOnServer(id: String) =
        (server.row(TripbookType.TRIP, id)?.get("dayNotes") as? JsonObject)?.mapValues { (it.value as JsonPrimitive).content }

    @Test
    fun `writing another day does not answer for the one that is asked about`() = runTest {
        val id = tripWithAClash()
        repository.setDayNote(account, id, "2026-07-11", "other day", "")
        assertEquals(listOf("mine", "other day", null), trip().days.map { it.note })
        syncNow()
        assertEquals(mapOf("2026-07-10" to "theirs", "2026-07-11" to "other day"), notesOnServer(id))
        assertEquals("mine" to "theirs", attention().single().fields.single().let { it.mine to it.server })
    }

    @Test
    fun `answering about a day does not lose another one that is on its way`() = runTest {
        val id = tripWithAClash()
        repository.setDayNote(account, id, "2026-07-11", "other day", "")
        sync.answer(account, attention().single(), AttentionAnswer.MINE)
        syncNow()
        assertEquals(mapOf("2026-07-10" to "mine", "2026-07-11" to "other day"), notesOnServer(id))
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `keeping what is mine is not lost when a third day changes on the web`() = runTest {
        val id = tripWithAClash()
        repository.setDayNote(account, id, "2026-07-11", "other day", "")
        sync.answer(account, attention().single(), AttentionAnswer.MINE)
        val notes = mapOf("2026-07-10" to JsonPrimitive("theirs"), "2026-07-12" to JsonPrimitive("third"))
        server.edit(TripbookType.TRIP, id, "dayNotes" to JsonObject(notes))
        syncNow()
        syncNow()
        assertEquals(
            mapOf("2026-07-10" to "mine", "2026-07-11" to "other day", "2026-07-12" to "third"), notesOnServer(id)
        )
    }

    @Test
    fun `what was written is still there if the web changes the same day again`() = runTest {
        val id = tripWithAClash()
        repository.setDayNote(account, id, "2026-07-11", "other day", "")
        server.edit(TripbookType.TRIP, id, "dayNotes" to JsonObject(mapOf("2026-07-10" to JsonPrimitive("theirs again"))))
        syncNow()
        syncNow()
        assertEquals("mine" to "theirs again", attention().single().fields.single().let { it.mine to it.server })
        assertEquals("other day", notesOnServer(id)?.get("2026-07-11"))
    }

    @Test
    fun `writing the day that is asked about changes what is asked`() = runTest {
        val id = tripWithAClash()
        repository.setDayNote(account, id, "2026-07-10", "mine and longer", "mine")
        syncNow()
        assertEquals("mine and longer", attention().single().fields.single().mine)
        assertEquals("theirs", notesOnServer(id)?.get("2026-07-10"))
    }

    @Test
    fun `a day that changed on the web while it was being written is asked`() = runTest {
        val id = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10"))
        syncNow()
        server.edit(TripbookType.TRIP, id, "dayNotes" to JsonObject(mapOf("2026-07-10" to JsonPrimitive("theirs"))))
        syncNow()
        repository.setDayNote(account, id, "2026-07-10", "mine", "")
        syncNow()
        assertEquals("mine" to "theirs", attention().single().fields.single().let { it.mine to it.server })
    }

    // ==================== What cannot wait for ever ====================

    @Test
    fun `a change nobody would recognise does not stay pending for ever`() = runTest {
        val collection = repository.saveCollection(account, PlaceCollection(name = "Lakes"))
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        val stop = repository.saveStop(account, StopDraft(tripId = trip, name = "Lake"))
        syncNow()
        val photo = uuidV7()
        server.add(TripbookType.TRIP_PHOTO, photo, "tripId" to JsonPrimitive(trip), "fileId" to JsonPrimitive(1))
        syncNow()
        val opened = place().toDraft()
        repository.savePlace(account, opened.copy(collectionIds = listOf(collection)), opened)
        repository.movePhoto(account, photo, stop)
        server.delete(TripbookType.COLLECTION, collection)
        server.delete(TripbookType.STOP, stop)
        // The push goes before the download, so the server is who says no.
        syncNow()
        attention().forEach { sync.answer(account, it, AttentionAnswer.DISCARD) }
        syncNow()
        assertEquals(0, pending(), "${store.data.value.entries.values.map { it.type to it.state }}")
        assertEquals(id, place().id)
    }

    @Test
    fun `a photo that never went up comes with its place when it is made again`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        syncNow()
        server.uploadFailure = IllegalStateException("no network")
        val image = byteArrayOf(1, 2, 3)
        repository.addPlacePhoto(account, id, image, "image/jpeg")
        server.delete(TripbookType.PLACE, id)
        sync.sync(account)
        sync.answer(account, attention().single(), AttentionAnswer.CREATE_AGAIN)
        server.uploadFailure = null
        syncNow()
        syncNow()
        assertEquals(listOf(image.toList()), server.images.values.map { it.toList() })
        assertNotNull(place().photos.single().fileId)
    }

    @Test
    fun `an image is not thrown away because the server does not know the photo`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        syncNow()
        server.uploadFailure = HttpException(404, "Tripbook is turned off")
        repository.addPlacePhoto(account, id, byteArrayOf(1, 2, 3), "image/jpeg")
        sync.sync(account)
        server.uploadFailure = null
        syncNow()
        assertEquals(1, server.images.size)
    }

    @Test
    fun `giving up a deletion that does not go up brings back what was deleted`() = runTest {
        val id = repository.saveTrip(account, TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10"))
        repository.saveStop(account, StopDraft(tripId = id, name = "Bled", date = "2026-07-10"))
        syncNow()
        val broken = manager(object : TripbookApi by server {
            override suspend fun push(clientId: String, mutations: List<TripbookMutation>): Nothing =
                throw HttpException(400, "no")
        })
        repository.deleteTrip(account, id)
        repeat(6) { broken.sync(account) }
        sync.answer(account, attention().single(), AttentionAnswer.DISCARD)
        syncNow()
        assertEquals("Bled", trip().stops.single().stop.name)
    }

    @Test
    fun `a server that refuses everything is not asked for ever`() = runTest {
        var asked = 0
        val refusing = manager(object : TripbookApi by server {
            override suspend fun push(clientId: String, mutations: List<TripbookMutation>): Nothing {
                asked++
                throw HttpException(403, "not here")
            }
        })
        repository.savePlace(account, PlaceDraft(name = "Bled"))
        assertTrue(refusing.sync(account).isFailure)
        assertEquals(2, asked)
        assertEquals(1, pending(), "the change waits")
    }

    @Test
    fun `a place that is gone is asked about once and never with the ids of its stops`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        syncNow()
        server.delete(TripbookType.PLACE, place)
        repository.ratePlace(account, place, 3)
        repository.saveStop(account, StopDraft(tripId = trip, placeId = place))
        syncNow()
        val asked = attention().single()
        assertEquals(AttentionKind.DELETED_ELSEWHERE to "Bled", asked.kind to asked.name)

        sync.answer(account, asked, AttentionAnswer.CREATE_AGAIN)
        syncNow()
        assertTrue(attention().isEmpty())
        assertEquals("Bled", trip().stops.single().place?.name)
        assertEquals(0, pending())
    }

    @Test
    fun `an expired session does not lose nor set aside what waits to go up`() = runTest {
        var isExpired = true
        val expiring = manager(object : TripbookApi by server {
            override suspend fun push(clientId: String, mutations: List<TripbookMutation>): TripbookPushResponse =
                if (isExpired) throw HttpException(401, "sign in again") else server.push(clientId, mutations)
        })
        repository.savePlace(account, PlaceDraft(name = "Bled", description = "written"))
        repeat(10) { assertTrue(expiring.sync(account).isFailure) }
        assertTrue(attention().isEmpty(), "it is not a problem of the change")
        isExpired = false
        expiring.sync(account).getOrThrow()
        assertEquals("written", server.rows.values.single { it.type == TripbookType.PLACE }.fields.string("description"))
        assertEquals(0, pending())
    }

    @Test
    fun `what arrives after the session is closed is not written`() = runTest {
        server.add(TripbookType.PLACE, uuidV7(), "name" to JsonPrimitive("Theirs"))
        val closing = manager(object : TripbookApi by server {
            override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?) =
                server.pull(cursor, limit, purgedVersion).also { store.clear() }
        })
        assertTrue(closing.sync(account).isFailure)
        assertTrue(store.data.value.rows.isEmpty())
        assertNull(store.data.value.state, "a cursor without its rows would leave the library empty for ever")
        syncNow()
        assertEquals("Theirs", place().place.name)
    }

    @Test
    fun `an image that waits is not thrown away when starting over is cut halfway`() = runTest {
        val id = repository.savePlace(account, PlaceDraft(name = "Bled"))
        server.uploadFailure = IllegalStateException("no network")
        repository.addPlacePhoto(account, id, byteArrayOf(1, 2, 3), "image/jpeg")
        sync.sync(account)
        server.resetBelow = server.clock
        val cut = manager(object : TripbookApi by server {
            override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?) =
                if (cursor == 0L) throw IllegalStateException("no network")
                else server.pull(cursor, limit, purgedVersion)
        })
        assertTrue(cut.sync(account).isFailure)
        server.uploadFailure = null

        sync.pushPending(account)
        syncNow()

        assertEquals(1, server.images.size)
    }
}
