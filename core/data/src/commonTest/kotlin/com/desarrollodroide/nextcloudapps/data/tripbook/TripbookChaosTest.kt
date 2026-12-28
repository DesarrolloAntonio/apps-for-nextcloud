package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.CATEGORY
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.COLLECTION
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.MEMBERSHIP
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.PHOTO
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.PLACE
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.STOP
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.TRIP
import com.desarrollodroide.nextcloudapps.data.tripbook.TripbookType.TRIP_PHOTO
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookOfflineModule
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPullPage
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/**
 * Two phones and the web on the same account, at random: each one changes and deletes what the others have in hand, and
 * the network fails before and after the server has saved. What goes wrong in a queue is two things half done at once,
 * and nobody writes all of those pairs by hand.
 *
 * In the end everybody has the same, nothing waits without anybody being asked, and every text that somebody wrote is
 * somewhere, unless whoever took it away had it in front. And each time that a phone syncs without anything going wrong,
 * the only thing left in it is what waits for the user.
 */
class TripbookChaosTest {

    @Test
    fun `two phones and the web end up with the same and no text is lost`() = runTest(timeout = 10.minutes) {
        repeat(ROUNDS) { seed -> play(seed) }
        val proof = "$imagesUp images up of $imagesAdded, refused with $refusals, and $quietSyncs syncs without trouble"
        assertTrue(imagesUp > ROUNDS / 4 && quietSyncs > ROUNDS, proof)
        assertEquals(PHOTO_ANSWERS.toSet(), refusals.filterValues { it >= ENOUGH }.keys, proof)
    }

    private var imagesAdded = 0
    private var imagesUp = 0
    private var quietSyncs = 0

    /** How many images got each answer. Null is none. */
    private val refusals = mutableMapOf<Int?, Int>()

    private suspend fun play(seed: Int) {
        val world = World(Random(seed))
        try {
            repeat(STEPS) { world.step() }
            world.settle()
            world.check()
        } catch (e: Throwable) {
            fail("Seed $seed: ${e.message}\n${world.log.joinToString("\n")}", e)
        } finally {
            world.phones.forEach { it.files.deleteAll() }
        }
        imagesAdded += world.images.size
        imagesUp += world.server.images.size
        quietSyncs += world.quietSyncs
        world.phones.flatMap { it.line.refusals }.forEach { refusals[it] = (refusals[it] ?: 0) + 1 }
    }

    private companion object {
        const val ROUNDS = 500

        /** Of each answer to an image, for it to say something. */
        const val ENOUGH = 10
        const val STEPS = 60
    }
}

private val account = NextcloudAccount(
    id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
)

private enum class Network { FINE, DOWN, ANSWER_LOST, STOPS_HALFWAY }

/** Not an exception, which the sync would take for a failure of the network. */
private class EndlessSync(message: String) : Error(message)

private const val MOST_REQUESTS = 50

/** The status that an image can be answered with when it is not taken. Null is that nothing is answered. */
private val PHOTO_ANSWERS = listOf(401, 404, 413, 423, 429, 500, 503, null)

/** Small, so that everything comes in several pages. */
private const val PAGE = 7

/** What one phone sees of the server. */
private class Line(private val server: FakeTripbookServer) : TripbookApi by server {
    var network = Network.FINE

    /** Happens on the phone while a request is on its way. */
    var meanwhile: (suspend () -> Unit)? = null

    /** The requests of one sync: one that repeats itself for ever would drain the battery without a word. */
    var requests = 0

    override suspend fun push(clientId: String, mutations: List<TripbookMutation>): TripbookPushResponse {
        if (++requests > MOST_REQUESTS) throw EndlessSync("It sends for ever $mutations")
        if (network == Network.DOWN) throw IllegalStateException("no network")
        if (network == Network.STOPS_HALFWAY) server.stopAt = { it.mutationId == mutations.last().mutationId }
        val answer = try {
            server.push(clientId, mutations)
        } finally {
            server.stopAt = { false }
        }
        meanwhile?.also { meanwhile = null }?.invoke()
        if (network == Network.ANSWER_LOST) throw IllegalStateException("connection lost")
        return answer
    }

    override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?): TripbookPullPage {
        if (network != Network.FINE) throw IllegalStateException("no network")
        val page = server.pull(cursor, minOf(limit, PAGE), purgedVersion)
        if (page.hasMore && cutsDownloads) throw IllegalStateException("connection lost")
        return page
    }

    var cutsDownloads = false

    /** What happens to each image. Null is that it arrives. */
    var photoFailure: () -> Exception? = { null }
    var losesPhotoAnswers = false
    val refusals = mutableListOf<Int?>()

    override suspend fun uploadPhoto(photoId: String, bytes: ByteArray, mime: String) {
        if (++requests > MOST_REQUESTS) throw EndlessSync("It sends the images for ever")
        if (network == Network.DOWN) throw IllegalStateException("no network")
        photoFailure()?.let {
            refusals += (it as? HttpException)?.statusCode
            throw it
        }
        server.uploadPhoto(photoId, bytes, mime)
        if (losesPhotoAnswers) throw IllegalStateException("connection lost")
    }
}

private class Phone(val name: String, server: FakeTripbookServer) {
    val line = Line(server)
    val dao = FakeTripbookDao()
    val store = FakeTripbookStore(dao)
    val files = testFiles()
    val sync = TripbookSyncManager(line, store, dao, PlacePhotoUploader(line, store, dao, files))
    val edits = TripbookEdits(store)
    val repository = TripbookRepositoryImpl(store, dao, line, files)
    private val module = TripbookOfflineModule(sync, repository)

    val hasNothingWaiting: Boolean get() = store.data.value.entries.isEmpty() && dao.uploads.value.isEmpty()

    /** Everything that could go without asking anybody has gone. */
    suspend fun checkOnlyTheUserCanGoOn() {
        val count = module.observePendingCount(account).first()
        check(count == 0) {
            "$name says that $count can still go up, of ${store.data.value.entries.values.map { "${it.type} ${it.entityId.takeLast(6)} ${it.state}" }} " +
                "and the images ${dao.uploads.value.map { "${it.photoId.takeLast(6)} ${it.failures}" }}"
        }
    }

    fun shown(type: TripbookType) =
        store.data.value.rows.values.filter { it.type == type && it.visibility == RowVisibility.SHOWN }

    suspend fun attention() = sync.observeAttention(account).first()
}

private class World(private val random: Random) {
    val log = mutableListOf<String>()
    val server = FakeTripbookServer()
    val phones = listOf(Phone("A", server), Phone("B", server))

    /** Every text that is written has a mark of its own: `<12>`. */
    private var marks = 0
    private val written = mutableSetOf<String>()

    /** The ones that somebody took away with them in front, or that went with what was deleted. */
    private val takenAway = mutableSetOf<String>()

    /** How many times what was made may be on the server: once, and one more each time it was made again. */
    private val copies = mutableMapOf<Pair<TripbookType, String>, Int>()

    /** The photo that each caption is of. It goes with it: without the photo there is nothing to ask about its caption. */
    private val captions = mutableMapOf<String, String>()

    /** The ones after which nothing but questions could be left. */
    var quietSyncs = 0

    /** What there is in the image of each photo, by its id. */
    val images = mutableMapOf<String, String>()

    private fun mark(): String = "<${++marks}>"
    private fun marksIn(value: Any?): Set<String> = MARK.findAll(value?.toString().orEmpty()).map { it.value }.toSet()
    private fun text(value: String) = JsonPrimitive(value)
    private fun <T> List<T>.pick(): T? = if (isEmpty()) null else this[random.nextInt(size)]
    private fun chance(percent: Int) = random.nextInt(100) < percent

    // ==================== Steps ====================

    suspend fun step() {
        val phone = phones[random.nextInt(phones.size)]
        when (random.nextInt(100)) {
            in 0..15 -> phone.makes()
            in 16..42 -> phone.changes()
            in 43..49 -> phone.deletes()
            in 50..73 -> phone.syncs()
            in 74..80 -> phone.attention().pick()?.let { phone.answers(it) }
            in 81..92 -> webChanges()
            in 93..97 -> webDeletes()
            else -> serverForgets()
        }
    }

    private suspend fun Phone.makes() {
        if (chance(50) && shown(PLACE).isNotEmpty()) return addsPhotos()
        val type = listOf(PLACE, PLACE, TRIP, STOP, STOP, COLLECTION, CATEGORY, MEMBERSHIP, PHOTO).pick()!!
        val fields = buildMap<String, JsonElement> {
            if (type != MEMBERSHIP && type != PHOTO) put("name", text(mark().also { copies[type to it] = 1 }))
            when (type) {
                PLACE -> {
                    if (chance(50)) put("description", text(mark()))
                    if (chance(50)) putAll(position())
                    if (chance(30)) shown(CATEGORY).pick()?.let { put("category", text(it.id)) }
                }
                TRIP -> if (chance(50)) put("notes", text(mark()))
                STOP -> {
                    put("tripId", text(shown(TRIP).pick()?.id ?: return))
                    if (chance(40)) put("note", text(mark()))
                    if (chance(60)) shown(PLACE).pick()?.let { putAll(at(it.id)) }
                }
                MEMBERSHIP -> {
                    val place = shown(PLACE).pick()?.id ?: return
                    val collection = shown(COLLECTION).pick()?.id ?: return
                    val isThere = shown(MEMBERSHIP).any { it.fields.string("placeId") == place && it.fields.string("collectionId") == collection }
                    if (isThere) return
                    put("placeId", text(place))
                    put("collectionId", text(collection))
                }
                PHOTO -> {
                    put("placeId", text(shown(PLACE).pick()?.id ?: return))
                    put("position", JsonPrimitive(0))
                    put("caption", text(mark()))
                }
                else -> Unit
            }
        }
        written += marksIn(fields)
        val id = edits.change(account.key) { create(type, fields) }
        marksIn(fields["caption"]).forEach { captions[it] = id }
        note("$name makes $type ${id.takeLast(6)} $fields")
    }

    private suspend fun Phone.addsPhotos() {
        val place = shown(PLACE).pick()?.id ?: return
        repeat(random.nextInt(1, 4)) {
            val image = "image ${images.size}"
            val id = repository.addPlacePhoto(account, place, image.encodeToByteArray(), "image/jpeg")
            images[id] = image
            note("$name adds the photo ${id.takeLast(6)} to PLACE ${place.takeLast(6)}")
        }
    }

    private fun position() = mapOf(
        "latitude" to JsonPrimitive(random.nextInt(-80, 80)), "longitude" to JsonPrimitive(random.nextInt(-170, 170))
    )

    private fun at(place: String) = mapOf("placeId" to text(place), "match" to text("confirmed"))

    /** [old] is what whoever writes has in front: it is replaced, or something is added to it. */
    private fun newText(old: String?): JsonElement {
        if (old != null && chance(40)) return text("$old ${mark()}")
        takenAway += marksIn(old)
        return text(mark())
    }

    /** Hides a photo, shows it, or takes it to another stop. */
    private suspend fun Phone.movesAPhoto() {
        val photo = shown(TRIP_PHOTO).pick() ?: return
        val stop = shown(STOP).filter { it.parentId == photo.parentId }.pick()
        val isHidden = photo.fields.string("hidden") == "true"
        val fields = if (chance(50)) mapOf("hidden" to JsonPrimitive(!isHidden)) else mapOf("stopId" to (stop?.let { text(it.id) } ?: JsonNull))
        edits.change(account.key) { update(TRIP_PHOTO, photo.id, fields) }
        note("$name changes TRIP_PHOTO ${photo.id.takeLast(6)} $fields")
        val isShown = shown(TRIP_PHOTO).firstOrNull { it.id == photo.id }?.fields?.string("hidden") == "false"
        if (!isShown || chance(50)) return
        edits.change(account.key) { update(TRIP, photo.parentId!!, mapOf("coverPhotoId" to text(photo.id))) }
        note("$name makes it the cover of its trip")
    }

    private suspend fun Phone.changes() {
        if (chance(15)) return movesAPhoto()
        val row = CHANGED.flatMap { shown(it) }.pick() ?: return
        if (row.type == TRIP && chance(40)) {
            val day = DAYS.pick()!!
            val old = (row.fields[DAY_NOTES] as? JsonObject)?.string(day)
            val note = newText(old).also { written += marksIn(it) }
            edits.change(account.key) { updateDayNote(row.id, day, note, before = null) }
            return note("$name writes $note on $day of TRIP ${row.id.takeLast(6)}")
        }
        val photo = shown(PHOTO).filter { it.parentId == row.id }.pick()?.takeIf { row.type == PLACE && chance(40) }
        val fields = photo?.let { mapOf("coverPhotoId" to text(it.id)) }
            ?: changeOf(row.type, row.fields) { shown(it).pick()?.id }
        written += marksIn(fields)
        marksIn(fields["caption"]).forEach { captions[it] = row.id }
        edits.change(account.key) { update(row.type, row.id, fields) }
        note("$name changes ${row.type} ${row.id.takeLast(6)} $fields")
    }

    private fun changeOf(type: TripbookType, old: JsonObject, other: (TripbookType) -> String?): Map<String, JsonElement> {
        if (type == PHOTO) return mapOf("caption" to newText(old.string("caption")))
        val long = when (type) {
            TRIP -> "notes"
            STOP -> "note"
            else -> "description"
        }
        fun textOf(field: String) = mapOf(field to newText(old.string(field)))
        return when (random.nextInt(8)) {
            0, 1 -> textOf("name")
            2, 3, 4 -> if (type == CATEGORY) textOf("name") else textOf(long)
            else -> when (type) {
                PLACE -> when (random.nextInt(4)) {
                    0 -> position()
                    1 -> mapOf("rating" to JsonPrimitive(random.nextInt(1, 6)))
                    2 -> mapOf("tags" to JsonArray(List(random.nextInt(4)) { text("tag${random.nextInt(5)}") }.distinct()))
                    else -> mapOf("category" to text(other(CATEGORY) ?: "general"))
                }
                TRIP -> mapOf("startDate" to text(DAYS.first()), "endDate" to text(DAYS.pick()!!))
                STOP -> other(PLACE)?.takeIf { chance(60) }?.let { at(it) }
                    ?: mapOf("placeId" to JsonNull, "match" to JsonNull)
                else -> textOf("name")
            }
        }
    }

    private suspend fun Phone.deletes() {
        val row = (CHANGED + MEMBERSHIP).flatMap { shown(it) }.pick() ?: return
        takeAwayWhole(row)
        edits.change(account.key) { delete(row.type, row.id) }
        note("$name deletes ${row.type} ${row.id.takeLast(6)}")
    }

    /** A row with what hangs from it, and with what was waiting to go up. */
    private fun Phone.takeAwayWhole(row: TripbookRow) {
        val data = store.data.value
        val all = data.rows.values.filter { it.parentId == row.id } + row
        val ids = all.map { it.id }.toSet()
        all.forEach { takenAway += marksIn(it.fields) }
        data.entries.values.filter { it.entityId in ids }.forEach { takenAway += marksIn(it.fields) }
    }

    private suspend fun Phone.syncs() {
        line.network = listOf(Network.FINE, Network.FINE, Network.DOWN, Network.ANSWER_LOST, Network.STOPS_HALFWAY).pick()!!
        if (chance(25)) line.meanwhile = { if (chance(70)) changes() else deletes() }
        server.repeatsWithoutRow = chance(40)
        line.cutsDownloads = chance(15)
        val arePhotosFine = chance(40)
        if (!arePhotosFine) line.photoFailure = { if (chance(25)) null else photoFailure() }
        line.losesPhotoAnswers = !arePhotosFine && chance(20)
        val isAllFine = line.network == Network.FINE && line.meanwhile == null && !line.cutsDownloads && arePhotosFine
        note("$name syncs, ${line.network}${if (arePhotosFine) "" else " and trouble with the images"}")
        whileDeleting { if (chance(70)) sync.sync(account) else sync.pushPending(account) }
        line.network = Network.FINE
        line.cutsDownloads = false
        line.meanwhile = null
        line.photoFailure = { null }
        line.losesPhotoAnswers = false
        if (isAllFine) {
            checkOnlyTheUserCanGoOn()
            quietSyncs++
        }
    }

    private fun photoFailure(): Exception {
        val status = PHOTO_ANSWERS.pick() ?: return IllegalStateException("timeout")
        return HttpException(status, "Failed to upload a photo: $status")
    }

    /** Deleting wins on the server, also over what whoever deletes has not seen. */
    private suspend fun whileDeleting(block: suspend () -> Unit) {
        phones.forEach { it.line.requests = 0 }
        val before = server.rows.values.filter { !it.deleted }
        block()
        before.filter { it.deleted }.forEach { takenAway += marksIn(it.fields) }
    }

    private suspend fun webChanges() {
        val live = server.rows.values.filter { !it.deleted }
        if (chance(15)) {
            val name = mark().also { copies[PLACE to it] = 1 }
            written += name
            server.add(PLACE, uuidV7(), "name" to text(name), "category" to text("general"))
            return note("web makes PLACE $name")
        }
        if (chance(20)) {
            val trip = live.filter { it.type == TRIP }.pick()?.fields?.string("id") ?: return
            server.add(TRIP_PHOTO, uuidV7(), "tripId" to text(trip), "stopId" to JsonNull, "hidden" to JsonPrimitive(chance(30)))
            return note("web imports a photo in TRIP ${trip.takeLast(6)}")
        }
        val row = live.filter { it.type in CHANGED }.pick() ?: return
        val id = row.fields.string("id")!!
        val fields = if (row.type == TRIP && chance(40)) {
            val notes = (row.fields[DAY_NOTES] as? JsonObject).orEmpty()
            val day = DAYS.pick()!!
            mapOf(DAY_NOTES to JsonObject(notes + (day to newText(JsonObject(notes).string(day)))))
        } else {
            changeOf(row.type, row.fields) { type -> live.filter { it.type == type }.pick()?.fields?.string("id") }
        }
        written += marksIn(fields)
        marksIn(fields["caption"]).forEach { captions[it] = id }
        server.edit(row.type, id, *fields.map { it.key to it.value }.toTypedArray())
        note("web changes ${row.type} ${id.takeLast(6)} $fields")
    }

    private suspend fun webDeletes() {
        val row = server.rows.values.filter { !it.deleted && it.type in CHANGED }.pick() ?: return
        val id = row.fields.string("id")!!
        whileDeleting { server.delete(row.type, id) }
        note("web deletes ${row.type} ${id.takeLast(6)}")
    }

    /** What was deleted long ago is not remembered for ever: whoever has not asked since starts again. */
    private fun serverForgets() {
        // Months go by. A phone that has not heard from the server in all that time, in the middle of an upload, is not
        // something it can tell from a new one.
        if (phones.any { phone -> phone.store.data.value.entries.values.any { it.state == EntryState.SENT } }) return
        server.rows.entries.removeAll { it.value.deleted }
        server.resetBelow = server.clock
        if (chance(50)) server.forgetResults = !server.forgetResults
        note("the server forgets what was deleted")
    }

    // ==================== Questions ====================

    private suspend fun Phone.answers(question: TripbookAttention, isLastTime: Boolean = false) {
        val options = when (question.kind) {
            AttentionKind.CONFLICT ->
                listOf(AttentionAnswer.MINE, AttentionAnswer.SERVER) + listOf(AttentionAnswer.BOTH).filter { question.canKeepBoth }
            AttentionKind.DELETED_ELSEWHERE -> listOf(AttentionAnswer.CREATE_AGAIN, AttentionAnswer.DISCARD)
            else -> if (isLastTime) listOf(AttentionAnswer.DISCARD) else listOf(AttentionAnswer.RETRY, AttentionAnswer.DISCARD)
        }
        val answer = options.pick()!!
        val row = store.data.value.rows.values.firstOrNull { it.id == question.thingId }
        when (answer) {
            AttentionAnswer.MINE -> question.fields.forEach { takenAway += marksIn(it.server) }
            AttentionAnswer.SERVER -> question.fields.forEach { takenAway += marksIn(it.mine) }
            AttentionAnswer.DISCARD -> {
                val losesAll = question.kind == AttentionKind.DELETED_ELSEWHERE || row?.version == 0L
                if (losesAll && row != null) takeAwayWhole(row) else question.fields.forEach { takenAway += marksIn(it.mine) }
            }
            AttentionAnswer.CREATE_AGAIN -> {
                val rows = store.data.value.rows.values.filter { it.id == question.thingId || it.parentId == question.thingId }
                rows.flatMap { row -> marksIn(row.fields.string("name")).map { row.type to it } }
                    .forEach { made -> copies[made]?.let { copies[made] = it + 1 } }
            }
            else -> Unit
        }
        note("$name answers $answer to ${question.kind} of ${question.thing} ${question.thingId.takeLast(6)} ${question.fields}")
        sync.answer(account, question, answer)
    }

    // ==================== The end ====================

    /** The network is back and everybody answers what they are asked. */
    suspend fun settle() {
        note("--- the network is back")
        repeat(SETTLING) { round ->
            phones.forEach { phone ->
                whileDeleting { phone.sync.sync(account).getOrThrow() }
                phone.checkOnlyTheUserCanGoOn()
                // Each one sees the answers of the other: two that always want both texts would never finish.
                phone.attention().firstOrNull()?.let {
                    phone.answers(it, isLastTime = round > SETTLING / 2)
                    whileDeleting { phone.sync.sync(account).getOrThrow() }
                }
            }
            if (phones.all { it.hasNothingWaiting }) {
                phones.forEach { it.sync.sync(account).getOrThrow() }
                return
            }
        }
    }

    suspend fun check() {
        val live = server.rows.values.filter { !it.deleted }
        phones.forEach { phone ->
            val data = phone.store.data.value
            check(phone.dao.uploads.value.isEmpty()) { "${phone.name} still has images ${phone.dao.uploads.value}" }
            check(data.entries.isEmpty()) {
                "${phone.name} still has waiting, asking ${phone.attention().size}: ${data.entries.values.map { "${it.type} ${it.entityId.takeLast(6)} ${it.state} ${it.reason} ${it.fields}" }}"
            }
            COMPARED.forEach { type ->
                val here = data.rows.values.filter { it.type == type }
                val hidden = here.filter { it.visibility != RowVisibility.SHOWN }
                check(hidden.isEmpty()) { "${phone.name} keeps out of sight ${hidden.map { "$type ${it.id.takeLast(6)} ${it.visibility}" }}" }
                val there = live.filter { it.type == type }.associateBy { it.fields.string("id")!! }
                check(here.map { it.id }.toSet() == there.keys) {
                    "${phone.name} has other rows of $type: only here ${here.map { it.id }.filter { it !in there }.map { it.takeLast(6) }}, " +
                        "only there ${(there.keys - here.map { it.id }.toSet()).map { it.takeLast(6) }}"
                }
                here.forEach { row ->
                    val other = there.getValue(row.id).fields
                    val different = type.writableFields.filter { !sameValue(row.fields[it], other[it]) }
                    check(different.isEmpty()) { "${phone.name} has $type ${row.id.takeLast(6)} with another $different: ${row.fields} / $other" }
                }
            }
        }
        live.filter { it.type == PHOTO }.map { it.fields.string("id")!! }.filter { it in images }.forEach { id ->
            val there = server.images[id]?.decodeToString()
            check(there == images[id]) { "The photo ${id.takeLast(6)} has another image on the server: $there" }
        }
        val kept = live.flatMap { marksIn(it.fields) }.toSet()
        val photos = live.filter { it.type == PHOTO }.map { it.fields.string("id") }
        val lost = (written - takenAway - kept).filter { it !in captions || captions[it] in photos }
        check(lost.isEmpty()) { "Nobody took away $lost" }
        copies.forEach { (made, times) ->
            val found = live.count { it.type == made.first && made.second in marksIn(it.fields.string("name")) }
            check(found <= times) { "$made is $found times, and it was made $times" }
        }
    }

    private fun note(what: String) {
        check(what.length < 20_000) { "Something grows without end: ${what.take(1_500)}" }
        log += what.take(600)
    }

    private companion object {
        val MARK = Regex("<\\d+>")
        val CHANGED = listOf(PLACE, TRIP, STOP, COLLECTION, CATEGORY, PHOTO)
        val COMPARED = CHANGED + MEMBERSHIP + TRIP_PHOTO
        val DAYS = listOf("2026-07-10", "2026-07-11", "2026-07-12")
        const val SETTLING = 60
    }
}
