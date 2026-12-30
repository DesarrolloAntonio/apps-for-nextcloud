package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.CATEGORY
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.COLLECTION
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.MEMBERSHIP
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.PLACE
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.STOP
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.TRIP
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPullPage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The upload and download of Tripbook against a server that follows the protocol. */
class TripbookSyncEngineTest {

    private val account = "alice@https://cloud.test.com"
    private val server = FakeTripbookServer()
    private val store = FakeTripbookStore()
    private var time = 1_780_000_000_000L
    private val now = { time++ }
    private val engine = TripbookSyncEngine(server, store, now)
    private val edits = TripbookEdits(store, now)
    private val answers = TripbookAnswers(store, now = now)

    private fun text(value: String) = JsonPrimitive(value)
    private fun tags(vararg values: String) = JsonArray(values.map { JsonPrimitive(it) })
    private fun days(vararg values: Pair<String, String>) = JsonObject(values.associate { it.first to JsonPrimitive(it.second) })

    private suspend fun create(type: TripbookType, vararg fields: Pair<String, JsonElement>) =
        edits.change(account) { create(type, mapOf(*fields)) }

    private suspend fun update(type: TripbookType, id: String, vararg fields: Pair<String, JsonElement>) =
        edits.change(account) { update(type, id, mapOf(*fields)) }

    private suspend fun delete(type: TripbookType, id: String) = edits.change(account) { delete(type, id) }

    private fun shown(type: TripbookType, id: String) =
        store.data.value.rows[type to id]?.takeIf { it.visibility == RowVisibility.SHOWN }?.fields

    private val outbox get() = store.data.value.entries.values.sortedBy { it.seq }
    private val waiting get() = outbox.filter { it.state.needsUser }

    /** A place that both sides have. */
    private suspend fun syncedPlace(vararg fields: Pair<String, JsonElement>): String {
        val id = create(PLACE, "name" to text("Hallstatt"), *fields)
        engine.sync(account).getOrThrow()
        return id
    }

    private suspend fun syncedTrip(vararg fields: Pair<String, JsonElement>): String {
        val id = create(TRIP, "name" to text("Alps"), *fields)
        engine.sync(account).getOrThrow()
        return id
    }

    // ==================== The usual ====================

    @Test
    fun `what is created without a connection shows at once and goes up later`() = runTest {
        val id = create(PLACE, "name" to text("Hallstatt"), "rating" to JsonPrimitive(5))
        assertEquals("Hallstatt", shown(PLACE, id)?.string("name"))

        assertEquals(1, engine.sync(account).getOrThrow())

        assertEquals("Hallstatt", server.row(PLACE, id)?.string("name"))
        assertTrue(outbox.isEmpty())
        assertTrue(store.data.value.rows.getValue(PLACE to id).version > 0)
    }

    @Test
    fun `several edits of the same place go up as one change`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "name" to text("A"))
        update(PLACE, id, "name" to text("B"), "rating" to JsonPrimitive(3))
        server.received.clear()

        engine.sync(account).getOrThrow()

        assertEquals(1, server.received.single().size)
        assertEquals("B", server.row(PLACE, id)?.string("name"))
    }

    @Test
    fun `an edit only sends what was touched and clears a value with an explicit null`() = runTest {
        val id = syncedPlace("description" to text("by the lake"), "rating" to JsonPrimitive(4))
        update(PLACE, id, "rating" to JsonNull)
        server.received.clear()

        engine.sync(account).getOrThrow()

        assertEquals(JsonObject(mapOf("rating" to JsonNull)), server.received.single().single().fields)
        assertEquals("by the lake", server.row(PLACE, id)?.string("description"))
    }

    @Test
    fun `setting the same value again is not a change`() = runTest {
        val id = syncedPlace("latitude" to JsonPrimitive(47.5622), "longitude" to JsonPrimitive(13.6493))
        update(PLACE, id, "latitude" to JsonPrimitive(47.56220000001), "name" to text("Hallstatt"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `half a position is sent whole`() = runTest {
        val id = syncedPlace("latitude" to JsonPrimitive(47.5), "longitude" to JsonPrimitive(13.6))
        update(PLACE, id, "latitude" to JsonPrimitive(48.0))
        assertEquals(setOf("latitude", "longitude"), outbox.single().fields.keys)
    }

    @Test
    fun `what others change arrives and unknown things are ignored`() = runTest {
        val id = syncedPlace()
        server.edit(PLACE, id, "name" to text("Hallstatt am See"))
        engine.sync(account).getOrThrow()
        assertEquals("Hallstatt am See", shown(PLACE, id)?.string("name"))
    }

    @Test
    fun `a place deleted here disappears at once and then on the server with what hangs from it`() = runTest {
        val place = syncedPlace()
        val collection = create(COLLECTION, "name" to text("Lakes"))
        val membership = create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(collection))
        engine.sync(account).getOrThrow()

        delete(PLACE, place)
        assertNull(shown(PLACE, place))
        assertNull(shown(MEMBERSHIP, membership))
        engine.sync(account).getOrThrow()

        assertNull(server.row(PLACE, place))
        assertNull(server.row(MEMBERSHIP, membership))
        assertNull(store.data.value.rows[PLACE to place])
        assertNotNull(shown(COLLECTION, collection))
    }

    @Test
    fun `what is created and deleted before going up never reaches the server`() = runTest {
        val id = create(PLACE, "name" to text("Oops"))
        delete(PLACE, id)
        engine.sync(account).getOrThrow()
        assertTrue(server.received.isEmpty())
        assertTrue(store.data.value.rows.isEmpty())
    }

    // ==================== Order and answers that get lost ====================

    @Test
    fun `when the answer is lost the same change goes again with its id and is not applied twice`() = runTest {
        val id = create(PLACE, "name" to text("Hallstatt"))
        server.loseNextAnswer = true
        assertTrue(engine.sync(account).isFailure)
        assertEquals(EntryState.SENT, outbox.single().state)
        val clock = server.clock

        update(PLACE, id, "rating" to JsonPrimitive(5))
        create(PLACE, "name" to text("Bled"))
        engine.sync(account).getOrThrow()

        val again = server.received[1]
        assertEquals(server.received[0].single().mutationId, again.first().mutationId, "the unanswered one goes first")
        assertTrue(again.map { it.mutationId }.zipWithNext().all { (a, b) -> a < b })
        assertEquals("5", server.row(PLACE, id)?.string("rating"))
        assertEquals(clock + 2, server.clock, "the first one was not applied again")
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a change made while the previous one is on its way is not a conflict with ourselves`() = runTest {
        val id = syncedPlace("description" to text("one"))
        update(PLACE, id, "description" to text("two"))
        server.onPush = {
            server.onPush = {}
            update(PLACE, id, "description" to text("three"))
        }

        engine.sync(account).getOrThrow()

        assertEquals("three", server.row(PLACE, id)?.string("description"))
        assertEquals("three", shown(PLACE, id)?.string("description"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `editing a new place while it is being created keeps the edit`() = runTest {
        val id = create(PLACE, "name" to text("Hal"))
        server.onPush = {
            server.onPush = {}
            update(PLACE, id, "name" to text("Hallstatt"))
        }
        engine.sync(account).getOrThrow()
        assertEquals("Hallstatt", server.row(PLACE, id)?.string("name"))
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun `deleting a place while its creation is on its way deletes it on the server too`() = runTest {
        val id = create(PLACE, "name" to text("Hal"))
        server.onPush = {
            server.onPush = {}
            delete(PLACE, id)
        }
        engine.sync(account).getOrThrow()
        assertNull(server.row(PLACE, id))
        assertTrue(store.data.value.rows.isEmpty() && outbox.isEmpty())
    }

    @Test
    fun `a stop linked to a place created after it does not arrive before the place`() = runTest {
        val trip = create(TRIP, "name" to text("Alps"))
        val stop = create(STOP, "tripId" to text(trip))
        val place = create(PLACE, "name" to text("Hallstatt"))
        update(STOP, stop, "placeId" to text(place), "match" to text("confirmed"))

        engine.sync(account).getOrThrow()

        assertEquals(place, server.row(STOP, stop)?.string("placeId"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a new place with its photo as the cover goes up although each one points to the other`() = runTest {
        val place = create(PLACE, "name" to text("Hallstatt"))
        val photo = create(TripbookType.PHOTO, "placeId" to text(place), "position" to JsonPrimitive(0))
        update(PLACE, place, "coverPhotoId" to text(photo))

        engine.sync(account).getOrThrow()

        assertEquals(photo, server.row(PLACE, place)?.string("coverPhotoId"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `deleting what the server has already forgotten asks nothing`() = runTest {
        val id = syncedPlace()
        server.rows.remove(PLACE to id)
        delete(PLACE, id)
        engine.sync(account).getOrThrow()
        assertTrue(store.data.value.rows.isEmpty() && outbox.isEmpty())
    }

    @Test
    fun `the server stopping halfway leaves the rest for the next time`() = runTest {
        val first = create(PLACE, "name" to text("One"))
        val second = create(PLACE, "name" to text("Two"))
        server.stopAt = { it.id == second }
        assertTrue(engine.sync(account).isFailure)
        assertNotNull(server.row(PLACE, first))
        assertEquals(second, outbox.single().entityId)

        server.stopAt = { false }
        engine.sync(account).getOrThrow()
        assertNotNull(server.row(PLACE, second))
    }

    @Test
    fun `a change the server never answers is set aside after five times and the others go on`() = runTest {
        val bad = create(PLACE, "name" to text("Bad"))
        val good = create(PLACE, "name" to text("Good"))
        server.stopAt = { it.id == bad }
        repeat(TripbookSyncEngine.MAX_FAILURES) { engine.sync(account) }
        assertEquals(EntryState.QUARANTINED, waiting.single().state)

        engine.sync(account).getOrThrow()
        assertNotNull(server.row(PLACE, good))
        assertNotNull(shown(PLACE, bad), "it is still on the phone")

        server.stopAt = { false }
        answers.retry(account, waiting.single().seq)
        engine.sync(account).getOrThrow()
        assertNotNull(server.row(PLACE, bad), "with its old id the server would have skipped it")
    }

    @Test
    fun `without a connection nothing is ever set aside`() = runTest {
        create(PLACE, "name" to text("One"))
        server.onPush = { throw IllegalStateException("no network") }
        repeat(20) { assertTrue(engine.sync(account).isFailure) }
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun `one malformed change does not stop the good ones`() = runTest {
        val good = List(3) { create(PLACE, "name" to text("Good $it")) }
        val bad = create(PLACE, "name" to text("Bad"))
        val last = create(PLACE, "name" to text("Last"))
        server.malformed = { it.id == bad }

        engine.sync(account).getOrThrow()

        (good + last).forEach { assertNotNull(server.row(PLACE, it)) }
        assertEquals(bad, waiting.single().entityId)
    }

    @Test
    fun `a batch that is too large is split`() = runTest {
        val ids = List(6) { create(PLACE, "name" to text("Place $it"), "description" to text("x".repeat(2_000))) }
        server.maxBytes = 5_000
        engine.sync(account).getOrThrow()
        ids.forEach { assertNotNull(server.row(PLACE, it)) }
    }

    @Test
    fun `more than two hundred changes go in several batches`() = runTest {
        repeat(450) { create(PLACE, "name" to text("Place $it")) }
        assertEquals(450, engine.sync(account).getOrThrow())
        assertTrue(server.received.all { it.size <= 200 })
    }

    // ==================== A phone with an old copy ====================

    @Test
    fun `a counter that went back does not lose what is written afterwards`() = runTest {
        repeat(3) { create(PLACE, "name" to text("Old $it")); engine.sync(account).getOrThrow() }
        val client = store.data.value.state!!.clientId
        store.data.value = store.data.value.copy(state = store.data.value.state!!.copy(nextMutationId = 2))

        val id = create(PLACE, "name" to text("New"))
        engine.sync(account).getOrThrow()

        assertEquals("New", server.row(PLACE, id)?.string("name"))
        assertNotEquals(client, store.data.value.state!!.clientId)
    }

    @Test
    fun `a counter that went back is noticed even when the batch goes past what the server knows`() = runTest {
        repeat(2) { create(PLACE, "name" to text("Old $it")); engine.sync(account).getOrThrow() }
        store.data.value = store.data.value.copy(state = store.data.value.state!!.copy(nextMutationId = 1))
        val ids = List(5) { create(PLACE, "name" to text("New $it")) }
        engine.sync(account).getOrThrow()
        ids.forEach { assertNotNull(server.row(PLACE, it)) }
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a change whose result the server forgot is sent again as new`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "rating" to JsonPrimitive(2))
        server.loseNextAnswer = true
        engine.sync(account)
        server.forgetResults = true

        engine.sync(account).getOrThrow()

        assertEquals("2", server.row(PLACE, id)?.string("rating"))
        assertTrue(outbox.isEmpty())
    }

    // ==================== Conflicts ====================

    @Test
    fun `different fields changed on both sides are both kept`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "rating" to JsonPrimitive(5))
        server.edit(PLACE, id, "description" to text("from the web"))
        engine.sync(account).getOrThrow()
        val row = assertNotNull(server.row(PLACE, id))
        assertEquals("5" to "from the web", row.string("rating") to row.string("description"))
        assertEquals("from the web", shown(PLACE, id)?.string("description"))
    }

    @Test
    fun `a rating changed on both sides keeps the one of the phone`() = runTest {
        val id = syncedPlace("rating" to JsonPrimitive(1))
        update(PLACE, id, "rating" to JsonPrimitive(5))
        server.edit(PLACE, id, "rating" to JsonPrimitive(2))
        engine.sync(account).getOrThrow()
        assertEquals("5", server.row(PLACE, id)?.string("rating"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a text changed on both sides waits for the user and shows what was written here`() = runTest {
        val id = syncedPlace("description" to text("base"))
        update(PLACE, id, "description" to text("mine"), "rating" to JsonPrimitive(4))
        server.edit(PLACE, id, "description" to text("theirs"))

        engine.sync(account).getOrThrow()

        assertEquals("theirs", server.row(PLACE, id)?.string("description"))
        assertEquals("4", server.row(PLACE, id)?.string("rating"), "the rest goes up")
        assertEquals("mine", shown(PLACE, id)?.string("description"))
        assertEquals(EntryState.CONFLICT, waiting.single().state)
    }

    private suspend fun textConflict(): String {
        val id = syncedPlace("description" to text("base"))
        update(PLACE, id, "description" to text("mine"))
        server.edit(PLACE, id, "description" to text("theirs"))
        engine.sync(account).getOrThrow()
        return id
    }

    @Test
    fun `answering a conflict with mine replaces the text of the server`() = runTest {
        val id = textConflict()
        answers.keepMine(account, waiting.single().seq)
        engine.sync(account).getOrThrow()
        assertEquals("mine", server.row(PLACE, id)?.string("description"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `answering a conflict with both keeps one text after the other`() = runTest {
        val id = textConflict()
        answers.keepBoth(account, waiting.single().seq)
        engine.sync(account).getOrThrow()
        assertEquals("theirs\n\nmine", server.row(PLACE, id)?.string("description"))
    }

    @Test
    fun `answering a conflict with the server one brings its text back`() = runTest {
        val id = textConflict()
        answers.discard(account, waiting.single().seq)
        assertEquals("theirs", shown(PLACE, id)?.string("description"))
        engine.sync(account).getOrThrow()
        assertEquals("theirs", server.row(PLACE, id)?.string("description"))
    }

    @Test
    fun `a text written again while it waits for an answer updates mine and does not go up`() = runTest {
        val id = textConflict()
        update(PLACE, id, "description" to text("mine, longer"))
        engine.sync(account).getOrThrow()
        assertEquals("theirs", server.row(PLACE, id)?.string("description"))
        assertEquals("mine, longer", waiting.single().fields.string("description"))
    }

    @Test
    fun `a conflict ends by itself when the server ends up with the same text`() = runTest {
        val id = textConflict()
        server.edit(PLACE, id, "description" to text("mine"))
        engine.sync(account).getOrThrow()
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a text edited on the web while two edits were made here is not overwritten`() = runTest {
        val id = syncedPlace("description" to text("base"))
        update(PLACE, id, "rating" to JsonPrimitive(3))
        server.onPush = {
            server.onPush = {}
            update(PLACE, id, "description" to text("mine"))
            server.edit(PLACE, id, "description" to text("theirs"))
        }

        engine.sync(account).getOrThrow()

        assertEquals("theirs", server.row(PLACE, id)?.string("description"))
        assertEquals("mine", waiting.single().fields.string("description"))
    }

    @Test
    fun `tags added and removed on each side are merged`() = runTest {
        val id = syncedPlace("tags" to tags("lake", "village"))
        update(PLACE, id, "tags" to tags("lake", "hiking"))
        server.edit(PLACE, id, "tags" to tags("lake", "village", "unesco"))
        engine.sync(account).getOrThrow()
        assertTrue(sameValue(tags("lake", "unesco", "hiking"), server.row(PLACE, id)?.get("tags")))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `the notes of different days are merged and the same day asks`() = runTest {
        val id = syncedTrip("dayNotes" to days("2026-07-10" to "a", "2026-07-11" to "b"))
        update(TRIP, id, "dayNotes" to days("2026-07-10" to "mine", "2026-07-11" to "b", "2026-07-12" to "new"))
        server.edit(TRIP, id, "dayNotes" to days("2026-07-10" to "theirs", "2026-07-11" to "b", "2026-07-13" to "web"))

        engine.sync(account).getOrThrow()

        val expected = days("2026-07-10" to "theirs", "2026-07-11" to "b", "2026-07-12" to "new", "2026-07-13" to "web")
        assertTrue(sameValue(expected, server.row(TRIP, id)?.get("dayNotes")), "${server.row(TRIP, id)?.get("dayNotes")}")
        assertEquals(setOf("dayNotes/2026-07-10"), waiting.single().fields.keys)

        answers.keepBoth(account, waiting.single().seq)
        engine.sync(account).getOrThrow()
        assertEquals("theirs\n\nmine", (server.row(TRIP, id)?.get("dayNotes") as JsonObject).string("2026-07-10"))
        assertEquals("web", (server.row(TRIP, id)?.get("dayNotes") as JsonObject).string("2026-07-13"))
    }

    // ==================== What the server refuses ====================

    @Test
    fun `one bad field does not take the good ones with it`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "description" to text("a long text"), "link" to text("not a url"))
        engine.sync(account).getOrThrow()
        assertEquals("a long text", server.row(PLACE, id)?.string("description"))
        assertEquals(setOf("link"), waiting.single().fields.keys)

        update(PLACE, id, "link" to text("https://hallstatt.net"))
        engine.sync(account).getOrThrow()
        assertEquals("https://hallstatt.net", server.row(PLACE, id)?.string("link"))
        assertTrue(outbox.isEmpty(), "writing it again answers it")
    }

    @Test
    fun `a category deleted on the web does not lose the description`() = runTest {
        val category = create(CATEGORY, "name" to text("Restaurants"))
        val id = syncedPlace()
        server.delete(CATEGORY, category)
        update(PLACE, id, "category" to text(category), "description" to text("good food"))
        engine.sync(account).getOrThrow()
        assertEquals("good food", server.row(PLACE, id)?.string("description"))
    }

    @Test
    fun `a new place that is refused stays with what hangs from it until it is corrected`() = runTest {
        val place = create(PLACE, "name" to text(" "))
        val collection = create(COLLECTION, "name" to text("Lakes"))
        val membership = create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(collection))
        engine.sync(account).getOrThrow()
        assertEquals(EntryState.REJECTED, waiting.single().state)
        assertNotNull(shown(PLACE, place))
        assertNotNull(shown(MEMBERSHIP, membership))

        update(PLACE, place, "name" to text("Hallstatt"))
        engine.sync(account).getOrThrow()
        assertNotNull(server.row(MEMBERSHIP, membership))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a place put in the same collection twice keeps the one of the server`() = runTest {
        val place = syncedPlace()
        val collection = create(COLLECTION, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        val theirs = uuidV7()
        server.add(MEMBERSHIP, theirs, "placeId" to text(place), "collectionId" to text(collection))
        val mine = create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(collection))
        engine.sync(account).getOrThrow()
        assertNull(shown(MEMBERSHIP, mine))
        assertNotNull(shown(MEMBERSHIP, theirs))
        assertTrue(outbox.isEmpty())
    }

    // ==================== Deleted elsewhere ====================

    @Test
    fun `a trip deleted elsewhere while it was edited can be made again with its stops`() = runTest {
        val trip = syncedTrip()
        val old = create(STOP, "tripId" to text(trip), "name" to text("Salzburg"))
        engine.sync(account).getOrThrow()
        server.delete(TRIP, trip)
        update(TRIP, trip, "notes" to text("take the train"))
        val new = create(STOP, "tripId" to text(trip), "name" to text("Hallstatt"))

        engine.sync(account).getOrThrow()

        assertNull(shown(TRIP, trip))
        assertTrue(waiting.isNotEmpty() && outbox.all { it.reason == REASON_DELETED })

        val again = assertNotNull(answers.createAgain(account, TRIP, trip))
        engine.sync(account).getOrThrow()
        assertEquals("take the train", server.row(TRIP, again)?.string("notes"))
        val stops = server.rows.values.filter { it.type == STOP && !it.deleted }
        assertEquals(setOf("Salzburg", "Hallstatt"), stops.map { it.fields.string("name") }.toSet())
        assertTrue(stops.all { it.fields.string("tripId") == again && it.fields.string("id") !in setOf(old, new) })
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a stop added to a trip deleted elsewhere is not lost`() = runTest {
        val trip = syncedTrip()
        server.delete(TRIP, trip)
        create(STOP, "tripId" to text(trip), "name" to text("Hallstatt"))
        engine.sync(account).getOrThrow()
        assertEquals("Hallstatt", waiting.single().fields.string("name"))
        assertEquals(RowVisibility.ORPHAN, store.data.value.rows.getValue(TRIP to trip).visibility)
    }

    @Test
    fun `discarding what was deleted elsewhere leaves nothing behind`() = runTest {
        val trip = syncedTrip()
        server.delete(TRIP, trip)
        update(TRIP, trip, "notes" to text("take the train"))
        engine.sync(account).getOrThrow()
        answers.discard(account, waiting.single().seq)
        assertTrue(outbox.isEmpty())
        assertTrue(store.data.value.rows.keys.none { it.first == TRIP })
    }

    @Test
    fun `a place deleted elsewhere and not touched here just goes away`() = runTest {
        val id = syncedPlace()
        server.delete(PLACE, id)
        engine.sync(account).getOrThrow()
        assertTrue(store.data.value.rows.isEmpty() && outbox.isEmpty())
    }

    @Test
    fun `a place deleted on both sides is not asked about`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "rating" to JsonPrimitive(1))
        delete(PLACE, id)
        server.delete(PLACE, id)
        engine.sync(account).getOrThrow()
        assertTrue(store.data.value.rows.isEmpty() && outbox.isEmpty())
    }

    // ==================== Two things at once ====================

    @Test
    fun `answering about something deleted while the question was open does not lose the text`() = runTest {
        val id = textConflict()
        val question = waiting.single().seq
        server.delete(PLACE, id)
        engine.sync(account).getOrThrow()

        answers.keepMine(account, question)

        assertEquals("mine", outbox.singleOrNull()?.fields?.string("description"), "it is lost and nobody asks")
    }

    @Test
    fun `a long row that is not repeated in the answer does not hide what the web wrote`() = runTest {
        val id = syncedPlace("description" to text("base"))
        server.edit(PLACE, id, "description" to text("theirs"))
        update(PLACE, id, "rating" to JsonPrimitive(3))
        server.loseNextAnswer = true
        engine.push(account)
        update(PLACE, id, "description" to text("mine"))
        server.repeatsWithoutRow = true

        engine.sync(account).getOrThrow()

        assertEquals("theirs", server.row(PLACE, id)?.string("description"))
        assertEquals("mine", waiting.single().fields.string("description"))
    }

    @Test
    fun `a trip the server has forgotten is made again with its stops`() = runTest {
        val trip = syncedTrip()
        create(STOP, "tripId" to text(trip), "name" to text("Salzburg"))
        engine.sync(account).getOrThrow()
        server.delete(TRIP, trip)
        server.rows.clear()
        server.resetBelow = server.clock
        update(TRIP, trip, "notes" to text("take the train"))
        engine.sync(account).getOrThrow()

        assertNotNull(answers.createAgain(account, TRIP, trip))
        engine.sync(account).getOrThrow()

        val stops = server.rows.values.filter { it.type == STOP && !it.deleted }
        assertEquals(listOf("Salzburg"), stops.map { it.fields.string("name") })
    }

    @Test
    fun `a stop at a place the server has forgotten keeps its name`() = runTest {
        val place = syncedPlace("latitude" to JsonPrimitive(47.56), "longitude" to JsonPrimitive(13.64))
        val trip = syncedTrip()
        server.delete(PLACE, place)
        server.rows.remove(PLACE to place)
        server.resetBelow = server.clock
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))

        engine.sync(account).getOrThrow()

        assertEquals("Hallstatt", server.row(STOP, stop)?.string("name"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a stop moved to another place does not take the name of the one that is gone`() = runTest {
        val gone = syncedPlace("latitude" to JsonPrimitive(47.56), "longitude" to JsonPrimitive(13.64))
        val bled = create(PLACE, "name" to text("Bled"))
        val trip = syncedTrip()
        val stop = create(STOP, "tripId" to text(trip))
        engine.sync(account).getOrThrow()
        server.delete(PLACE, gone)
        update(STOP, stop, "placeId" to text(gone), "match" to text("confirmed"))
        server.loseNextAnswer = true
        engine.push(account)
        update(STOP, stop, "placeId" to text(bled), "match" to text("confirmed"))

        engine.sync(account).getOrThrow()

        assertEquals(bled, server.row(STOP, stop)?.string("placeId"))
        assertNull(server.row(STOP, stop)?.string("name"), "it is the name of the other place")
    }

    @Test
    fun `what was corrected while it was being refused is what stays`() = runTest {
        val id = syncedPlace()
        update(PLACE, id, "link" to text("nonsense"))
        server.onPush = {
            server.onPush = {}
            update(PLACE, id, "link" to text("https://hallstatt.net"))
        }
        engine.sync(account).getOrThrow()
        assertEquals("https://hallstatt.net", shown(PLACE, id)?.string("link"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a place put back in a collection stays in it`() = runTest {
        val place = syncedPlace()
        val lakes = create(COLLECTION, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        val first = create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(lakes))
        server.loseNextAnswer = true
        engine.push(account)
        delete(MEMBERSHIP, first)
        create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(lakes))

        engine.sync(account).getOrThrow()

        assertEquals(1, server.rows.values.count { it.type == MEMBERSHIP && !it.deleted })
    }

    @Test
    fun `a place taken out of a collection does not come back because the web had put it in too`() = runTest {
        val place = syncedPlace()
        val lakes = create(COLLECTION, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        server.add(MEMBERSHIP, uuidV7(), "placeId" to text(place), "collectionId" to text(lakes))
        val mine = create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(lakes))
        server.loseNextAnswer = true
        engine.push(account)
        delete(MEMBERSHIP, mine)

        engine.sync(account).getOrThrow()

        assertEquals(0, server.rows.values.count { it.type == MEMBERSHIP && !it.deleted })
    }

    @Test
    fun `a new place whose correction is refused too waits for the user and is not sent for ever`() = runTest {
        val place = create(PLACE, "name" to text("Bled"), "link" to text("nonsense"))
        server.onPush = {
            server.onPush = { check(server.received.size < 10) { "it is sent for ever" } }
            update(PLACE, place, "link" to text("more nonsense"))
        }

        engine.sync(account).getOrThrow()

        assertEquals(text("more nonsense"), waiting.single().fields["link"])
        assertEquals("Bled", server.row(PLACE, place)?.string("name"))
    }

    @Test
    fun `a new place that is still refused keeps what was corrected meanwhile`() = runTest {
        val place = create(PLACE, "name" to text(" "), "link" to text("nonsense"))
        server.onPush = {
            server.onPush = {}
            update(PLACE, place, "link" to text("https://bled.si"))
        }

        engine.sync(account).getOrThrow()

        assertEquals("https://bled.si", shown(PLACE, place)?.string("link"))
        assertEquals("https://bled.si", waiting.single().fields.string("link"))
    }

    @Test
    fun `a stop deleted here does not come back when its trip is made again`() = runTest {
        val trip = syncedTrip()
        val stop = create(STOP, "tripId" to text(trip), "name" to text("Salzburg"))
        engine.sync(account).getOrThrow()
        update(TRIP, trip, "notes" to text("take the train"))
        delete(STOP, stop)
        server.delete(TRIP, trip)
        engine.sync(account).getOrThrow()

        assertNotNull(answers.createAgain(account, TRIP, trip))
        engine.sync(account).getOrThrow()

        assertTrue(server.rows.values.none { it.type == STOP && !it.deleted })
    }

    @Test
    fun `a photo moved to a new stop waits for it when the stop is refused at first`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        val photo = uuidV7()
        server.add(
            TripbookType.TRIP_PHOTO, photo, "tripId" to text(trip), "stopId" to JsonNull, "hidden" to JsonPrimitive(false)
        )
        engine.sync(account).getOrThrow()
        server.delete(PLACE, place)
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))
        update(TripbookType.TRIP_PHOTO, photo, "stopId" to text(stop))

        engine.sync(account).getOrThrow()

        assertEquals(stop, server.row(TripbookType.TRIP_PHOTO, photo)?.string("stopId"))
    }

    @Test
    fun `a place gets its new category once the category is corrected`() = runTest {
        val category = create(CATEGORY, "name" to text(" "))
        val place = create(PLACE, "name" to text("Bled"), "category" to text(category))
        engine.sync(account).getOrThrow()
        update(CATEGORY, category, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        assertEquals(category, server.row(PLACE, place)?.string("category"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a place that goes with its last question lets go of its stops`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        val category = create(CATEGORY, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        server.delete(CATEGORY, category)
        server.delete(PLACE, place)
        update(CATEGORY, category, "name" to text("Alpine lakes"))
        update(PLACE, place, "category" to text(category))
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))
        engine.sync(account).getOrThrow()

        answers.forget(account, CATEGORY, category)
        engine.sync(account).getOrThrow()

        assertEquals("Hallstatt", server.row(STOP, stop)?.string("name"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a place deleted on both sides lets go of the stop that was on its way`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        server.delete(PLACE, place)
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))
        server.loseNextAnswer = true
        engine.push(account)
        delete(PLACE, place)

        engine.sync(account).getOrThrow()

        assertEquals("Hallstatt", server.row(STOP, stop)?.string("name"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a hidden photo is shown again before it becomes the cover`() = runTest {
        val trip = syncedTrip()
        val photo = uuidV7()
        server.add(
            TripbookType.TRIP_PHOTO, photo, "tripId" to text(trip), "stopId" to JsonNull, "hidden" to JsonPrimitive(true)
        )
        engine.sync(account).getOrThrow()
        update(TRIP, trip, "notes" to text("take the train"))
        update(TripbookType.TRIP_PHOTO, photo, "hidden" to JsonPrimitive(false))
        update(TRIP, trip, "coverPhotoId" to text(photo))
        server.received.clear()

        engine.sync(account).getOrThrow()

        val sent = server.received.flatten()
        // TripGuard refuses a cover that is hidden.
        assertTrue(sent.indexOfFirst { it.id == photo } < sent.indexOfFirst { "coverPhotoId" in it.fields })
    }

    // ==================== What pointed to something deleted elsewhere ====================

    @Test
    fun `a stop at a place that was deleted elsewhere keeps its name and where it is`() = runTest {
        val place = syncedPlace("latitude" to JsonPrimitive(47.56), "longitude" to JsonPrimitive(13.64))
        val trip = syncedTrip()
        server.delete(PLACE, place)
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))

        engine.sync(account).getOrThrow()

        val row = assertNotNull(server.row(STOP, stop))
        assertEquals("Hallstatt" to "47.56", row.string("name") to row.string("latitude"))
        assertNull(row.string("placeId"))
        assertTrue(outbox.isEmpty(), "there is nothing the user can decide about it: $outbox")
    }

    @Test
    fun `a stop with a name of its own does not take the one of the place that is gone`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        val stop = create(STOP, "tripId" to text(trip), "name" to text("Lunch"))
        engine.sync(account).getOrThrow()
        server.delete(PLACE, place)
        update(STOP, stop, "placeId" to text(place), "match" to text("confirmed"))
        engine.sync(account).getOrThrow()
        assertEquals("Lunch", server.row(STOP, stop)?.string("name"))
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun `a place that is made again takes back the stops that were put at it`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        server.delete(PLACE, place)
        update(PLACE, place, "rating" to JsonPrimitive(3))
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))
        engine.sync(account).getOrThrow()

        val again = assertNotNull(answers.createAgain(account, PLACE, place))
        engine.sync(account).getOrThrow()

        assertEquals("3", server.row(PLACE, again)?.string("rating"))
        assertEquals(again to "confirmed", server.row(STOP, stop)?.let { it.string("placeId") to it.string("match") })
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a collection that is made again leaves nothing of the old one behind`() = runTest {
        val place = syncedPlace()
        val lakes = create(COLLECTION, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        server.delete(COLLECTION, lakes)
        update(COLLECTION, lakes, "name" to text("Alpine lakes"))
        create(MEMBERSHIP, "placeId" to text(place), "collectionId" to text(lakes))
        engine.sync(account).getOrThrow()

        val again = assertNotNull(answers.createAgain(account, COLLECTION, lakes))
        engine.sync(account).getOrThrow()

        val memberships = store.data.value.rows.values.filter { it.type == MEMBERSHIP }
        assertEquals(listOf(RowVisibility.SHOWN to again), memberships.map { it.visibility to it.fields.string("collectionId") })
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a change of something that is gone waits for its answer when what it points to is made again`() = runTest {
        val place = syncedPlace()
        val category = create(CATEGORY, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        server.delete(CATEGORY, category)
        server.delete(PLACE, place)
        update(CATEGORY, category, "name" to text("Alpine lakes"))
        update(PLACE, place, "category" to text(category))
        engine.sync(account).getOrThrow()
        server.received.clear()
        server.onPush = { check(server.received.size < 10) { "it is sent for ever" } }

        answers.createAgain(account, CATEGORY, category)
        engine.sync(account).getOrThrow()

        assertEquals(listOf(PLACE to EntryState.REJECTED), outbox.map { it.type to it.state })
    }

    @Test
    fun `a trip deleted so long ago that the server forgot it does not stay for a stop that was changed here`() = runTest {
        val trip = syncedTrip()
        val stop = create(STOP, "tripId" to text(trip), "name" to text("Lunch"))
        engine.sync(account).getOrThrow()
        server.delete(TRIP, trip)
        server.rows.clear()
        server.resetBelow = server.clock
        update(STOP, stop, "note" to text("by the lake"))
        engine.sync(account).getOrThrow()

        assertNull(shown(TRIP, trip))
        answers.forget(account, TRIP, trip)
        assertTrue(store.data.value.rows.isEmpty(), "${store.data.value.rows.keys}")
    }

    @Test
    fun `giving up something that is gone also ends the question about what only pointed to it`() = runTest {
        val place = syncedPlace()
        val category = create(CATEGORY, "name" to text("Lakes"))
        engine.sync(account).getOrThrow()
        server.delete(CATEGORY, category)
        server.delete(PLACE, place)
        update(CATEGORY, category, "name" to text("Alpine lakes"))
        update(PLACE, place, "category" to text(category))
        engine.sync(account).getOrThrow()

        answers.forget(account, CATEGORY, category)

        assertTrue(outbox.isEmpty(), "$outbox")
        assertTrue(store.data.value.rows.isEmpty(), "out of sight for ever: ${store.data.value.rows.keys}")
    }

    @Test
    fun `a trip made again has the note that clashed and the one written after it`() = runTest {
        val trip = syncedTrip()
        server.edit(TRIP, trip, "dayNotes" to days("2026-07-11" to "theirs"))
        edits.change(account) { updateDayNote(trip, "2026-07-11", text("mine"), before = null) }
        engine.sync(account).getOrThrow()
        edits.change(account) { updateDayNote(trip, "2026-07-10", text("later"), before = null) }
        server.delete(TRIP, trip)
        engine.sync(account).getOrThrow()

        val again = assertNotNull(answers.createAgain(account, TRIP, trip))
        engine.sync(account).getOrThrow()

        assertEquals(days("2026-07-11" to "mine", "2026-07-10" to "later"), server.row(TRIP, again)?.get("dayNotes"))
    }

    @Test
    fun `the note of a day that is on its way is asked about also if another day is written behind it`() = runTest {
        val trip = create(TRIP, "name" to text("Alps"))
        server.loseNextAnswer = true
        engine.push(account)
        edits.change(account) { updateDayNote(trip, "2026-07-12", text("mine"), before = null) }
        server.onPush = { mutations ->
            if (mutations.any { "dayNotes" in it.fields }) {
                server.edit(TRIP, trip, "dayNotes" to days("2026-07-12" to "theirs"))
                server.loseNextAnswer = true
                server.onPush = {}
            }
        }
        engine.push(account)
        edits.change(account) { updateDayNote(trip, "2026-07-10", text("another day"), before = null) }

        engine.sync(account).getOrThrow()

        assertEquals(mapOf("dayNotes/2026-07-12" to text("mine")), waiting.single().fields.toMap())
        assertEquals("another day", (server.row(TRIP, trip)?.get("dayNotes") as? JsonObject)?.string("2026-07-10"))
    }

    @Test
    fun `nothing is asked about something that was deleted while the server was refusing it`() = runTest {
        val trip = syncedTrip()
        server.delete(TRIP, trip)
        val stop = create(STOP, "tripId" to text(trip), "name" to text("Lunch"))
        server.loseNextAnswer = true
        engine.push(account)
        delete(STOP, stop)

        engine.push(account).getOrThrow()

        assertTrue(outbox.isEmpty(), "$outbox")
        assertNull(store.data.value.rows[STOP to stop])
    }

    @Test
    fun `the first note of a day is asked about also if another day is written on top`() = runTest {
        val trip = create(TRIP, "name" to text("Alps"))
        server.loseNextAnswer = true
        engine.push(account)
        edits.change(account) { updateDayNote(trip, "2026-07-10", text("mine"), before = null) }
        server.stopAt = { it.mutationId > 1 }
        engine.push(account)
        server.stopAt = { false }
        server.edit(TRIP, trip, "dayNotes" to days("2026-07-10" to "theirs"))
        edits.change(account) { updateDayNote(trip, "2026-07-11", text("another day"), before = null) }

        engine.sync(account).getOrThrow()

        assertEquals(mapOf("dayNotes/2026-07-10" to text("mine")), waiting.single().fields.toMap())
    }

    @Test
    fun `what is written after trying again something refused is not covered by what is on its way`() = runTest {
        val place = syncedPlace()
        update(PLACE, place, "link" to text("nonsense"))
        engine.sync(account).getOrThrow()
        update(PLACE, place, "name" to text("Bled"))
        server.loseNextAnswer = true
        engine.push(account)
        answers.retry(account, waiting.single().seq)

        update(PLACE, place, "name" to text("Bohinj"))

        assertEquals("Bohinj", shown(PLACE, place)?.string("name"))
    }

    @Test
    fun `something deleted while nobody knows if the server has it is deleted there too`() = runTest {
        val place = create(PLACE, "name" to text("Hallstatt"))
        server.loseNextAnswer = true
        engine.push(account)
        // The server does not remember how that ended, and stops before the phone can ask again.
        create(TRIP, "name" to text("Alps"))
        server.forgetResults = true
        server.stopAt = { it.type == TRIP.wire }
        engine.push(account)
        assertNotNull(server.row(PLACE, place), "the first time it did arrive")

        delete(PLACE, place)
        server.stopAt = { false }
        engine.sync(account).getOrThrow()

        assertNull(server.row(PLACE, place), "it would come back by itself")
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `the last text written in something refused is the one that stays`() = runTest {
        val trip = syncedTrip()
        server.delete(TRIP, trip)
        val stop = create(STOP, "tripId" to text(trip), "name" to text("Lunch"))
        server.loseNextAnswer = true
        engine.push(account)
        update(STOP, stop, "note" to text("before"))
        engine.push(account)

        update(STOP, stop, "note" to text("after"))

        assertEquals("after", shown(STOP, stop)?.string("note"))
    }

    @Test
    fun `giving up a place that is gone leaves its stops with its name`() = runTest {
        val place = syncedPlace()
        val trip = syncedTrip()
        server.delete(PLACE, place)
        update(PLACE, place, "rating" to JsonPrimitive(3))
        val stop = create(STOP, "tripId" to text(trip), "placeId" to text(place), "match" to text("confirmed"))
        engine.sync(account).getOrThrow()

        answers.forget(account, PLACE, place)
        engine.sync(account).getOrThrow()

        assertEquals("Hallstatt", server.row(STOP, stop)?.string("name"))
        assertNull(server.row(STOP, stop)?.string("placeId"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    @Test
    fun `a place whose category was deleted elsewhere is a general one and nothing is asked`() = runTest {
        val category = create(CATEGORY, "name" to text("Restaurants"))
        val id = syncedPlace()
        server.delete(CATEGORY, category)
        update(PLACE, id, "category" to text(category), "description" to text("good food"))
        engine.sync(account).getOrThrow()
        assertEquals("good food", server.row(PLACE, id)?.string("description"))
        assertTrue(outbox.isEmpty(), "$outbox")
    }

    // ==================== Download ====================

    @Test
    fun `a download in pages brings children before their parents and loses nothing`() = runTest {
        val paged = TripbookSyncEngine(server, store, now, pageSize = 2)
        val places = List(5) { uuidV7().also { id -> server.add(PLACE, id, "name" to text("Place")) } }
        val collection = uuidV7().also { server.add(COLLECTION, it, "name" to text("Lakes")) }
        val memberships = places.map { place -> uuidV7().also { server.add(MEMBERSHIP, it, "placeId" to text(place), "collectionId" to text(collection)) } }
        places.forEach { server.edit(PLACE, it, "rating" to JsonPrimitive(1)) }

        paged.sync(account).getOrThrow()

        places.forEach { assertNotNull(shown(PLACE, it)) }
        memberships.forEach { assertNotNull(shown(MEMBERSHIP, it)) }
        assertEquals(server.clock, store.data.value.state?.cursor)
    }

    @Test
    fun `an edit made during the download is not painted over`() = runTest {
        val id = syncedPlace("description" to text("base"))
        server.edit(PLACE, id, "rating" to JsonPrimitive(2))
        update(PLACE, id, "description" to text("mine"))
        server.onPush = { throw IllegalStateException("upload fails") }
        engine.sync(account)
        // The download alone: what is pending stays on top.
        store.write(account) { putRow(row(PLACE, id)!!) }
        assertEquals("mine", shown(PLACE, id)?.string("description"))
        server.onPush = {}
        engine.sync(account).getOrThrow()
        assertEquals("mine" to "2", server.row(PLACE, id)!!.let { it.string("description") to it.string("rating") })
    }

    @Test
    fun `when the server asks to start over the pending changes survive`() = runTest {
        val kept = syncedPlace()
        val gone = syncedPlace()
        update(PLACE, kept, "rating" to JsonPrimitive(5))
        val new = create(PLACE, "name" to text("New"))
        server.rows.remove(PLACE to gone)
        server.resetBelow = server.clock

        // The upload goes first and moves the clock: the cursor is still old.
        engine.sync(account).getOrThrow()

        assertNull(shown(PLACE, gone))
        assertEquals("5", shown(PLACE, kept)?.string("rating"))
        assertNotNull(server.row(PLACE, new))
        assertFalse(outbox.any())
    }

    /** Of more than one page, with something deleted so long ago that the server has forgotten it. */
    private fun aLongLibrary(): List<String> {
        val places = List(5) { uuidV7().also { id -> server.add(PLACE, id, "name" to text("Place")) } }
        val old = uuidV7().also { server.add(PLACE, it, "name" to text("Old")) }
        server.delete(PLACE, old)
        server.rows.remove(PLACE to old)
        server.resetBelow = server.clock - 1
        return places
    }

    @Test
    fun `a library of several pages arrives also when the server has forgotten old deletions`() = runTest {
        val places = aLongLibrary()

        TripbookSyncEngine(server, store, now, pageSize = 2).sync(account).getOrThrow()

        places.forEach { assertNotNull(shown(PLACE, it)) }
    }

    @Test
    fun `a download that was cut goes on from where it was`() = runTest {
        val places = aLongLibrary()
        val asked = mutableListOf<Long>()
        val cut = object : TripbookApi by server {
            override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?): TripbookPullPage {
                asked += cursor
                if (asked.size == 2) throw IllegalStateException("no network")
                return server.pull(cursor, limit, purgedVersion)
            }
        }
        val paged = TripbookSyncEngine(cut, store, now, pageSize = 2)
        assertTrue(paged.sync(account).isFailure)

        paged.sync(account).getOrThrow()

        assertEquals(1, asked.count { it == 0L }, "it started over: $asked")
        places.forEach { assertNotNull(shown(PLACE, it)) }
    }

    @Test
    fun `a server that does not say what it has forgotten is still understood`() = runTest {
        server.isOld = true
        val place = syncedPlace()
        server.delete(PLACE, place)
        server.rows.clear()
        server.resetBelow = server.clock - 1

        engine.sync(account).getOrThrow()

        assertNull(shown(PLACE, place))
    }

    @Test
    fun `a server that always asks to start over does not keep the phone downloading`() = runTest {
        syncedPlace()
        val stubborn = object : TripbookApi by server {
            override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?) =
                TripbookPullPage(cursor = 0, reset = true)
        }
        assertTrue(TripbookSyncEngine(stubborn, store, now).sync(account).isFailure)
    }

    @Test
    fun `the trips that are shared are known offline`() = runTest {
        val trip = syncedTrip()
        server.shared = setOf(trip)
        time += 11 * 60_000
        engine.sync(account).getOrThrow()
        assertNotNull(store.data.value.rows[TripbookType.SHARE to trip])
        server.shared = emptySet()
        engine.sync(account).getOrThrow()
        assertNotNull(store.data.value.rows[TripbookType.SHARE to trip], "it is a whole list: not asked every time")
        time += 11 * 60_000
        engine.sync(account).getOrThrow()
        assertNull(store.data.value.rows[TripbookType.SHARE to trip])
    }

    @Test
    fun `with nothing new the server is asked once and nothing is written on the rows`() = runTest {
        syncedPlace()
        val before = store.data.value.rows
        server.received.clear()
        engine.sync(account).getOrThrow()
        assertTrue(server.received.isEmpty(), "there was nothing to upload")
        assertEquals(before, store.data.value.rows)
    }

    // ==================== Ids ====================

    @Test
    fun `the ids are version 7 as the server wants them`() {
        val valid = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
        val ids = List(200) { uuidV7(1_780_000_000_000L + it) }
        assertTrue(ids.all { valid.matches(it) })
        assertEquals(ids, ids.sorted(), "they sort by the time they were made")
        assertEquals(200, ids.toSet().size)
    }
}
