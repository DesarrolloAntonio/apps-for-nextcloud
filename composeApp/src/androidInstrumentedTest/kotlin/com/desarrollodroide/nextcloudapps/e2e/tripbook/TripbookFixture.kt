package com.desarrollodroide.nextcloudapps.e2e.tripbook

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookOnlineRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.core.context.GlobalContext
import org.koin.core.qualifier.named

/**
 * What the Tripbook tests work with. It is made and deleted through the app itself, with the session that is open, and
 * it **only touches what starts with [PREFIX]**: the rest of the account is not of the tests.
 */
object TripbookFixture {

    const val PREFIX = "QA_"

    private val koin get() = GlobalContext.get()
    private val repository: TripbookRepository get() = koin.get()
    private val sync: TripbookSyncManagerContract get() = koin.get()
    private val api: TripbookApi get() = koin.get()

    private fun <T> withAccount(block: suspend (NextcloudAccount) -> T): T = runBlocking {
        block(checkNotNull(koin.get<AuthRepository>().getCurrentSession()) { "There is no session open" })
    }

    fun sync() = withAccount { sync.sync(it).getOrThrow() }

    fun library(): PlaceLibrary = withAccount { repository.observeLibrary(it).first() }

    fun placeId(name: String): String =
        checkNotNull(library().places.firstOrNull { it.place.name == name }?.id) { "There is no place $name" }

    fun place(id: String): PlaceItem =
        checkNotNull(library().places.firstOrNull { it.id == id }) { "There is no place $id" }

    /** What waits to go up. */
    fun pending(): Int = withAccount { sync.observePendingSyncCount(it).first() }

    /** What the server does not take, or what it asks. */
    fun attention(): List<TripbookAttention> = withAccount { sync.observeAttention(it).first() }

    /** As when the session is closed. The server keeps it all. */
    fun forgetEverythingHere() = runBlocking { repository.clearLocalCache() }

    /** All that the tests have made, as the screens see it before they put it in order. */
    fun ofTheTests(): Pair<List<PlaceItem>, List<TripDetails>> = withAccount { account ->
        val places = repository.observeLibrary(account).first().places.filter { it.place.name.startsWith(PREFIX) }
        val trips = repository.observeTrips(account).first().filter { it.trip.name.startsWith(PREFIX) }
        places.sortedBy { it.place.id } to trips.sortedBy { it.trip.id }
    }

    /** A change made on this device, as the ViewModels make them. It goes up with the next [sync]. */
    fun <T> edit(change: suspend TripbookRepository.(NextcloudAccount) -> T): T = withAccount { repository.change(it) }

    fun <T> online(ask: suspend TripbookOnlineRepository.(NextcloudAccount) -> T): T =
        withAccount { koin.get<TripbookOnlineRepository>().ask(it) }

    fun image(): ByteArray = drawnImage(0)

    /** Where the user lives, which is one for all the account: who changes it leaves it as it was. */
    fun home(): HomePoint? = library().settings.home

    fun setHome(home: HomePoint?) = withAccount { koin.get<TripbookOnlineRepository>().setHome(it, home) }

    /** Deletes everything of the tests, here and on the server. */
    fun clean() = withAccount { account ->
        sync.sync(account).getOrThrow()
        repository.observeTrips(account).first().map { it.trip }.filter { it.name.startsWith(PREFIX) }
            .forEach { repository.deleteTrip(account, it.id) }
        val library = repository.observeLibrary(account).first()
        library.places.map { it.place }.filter { it.name.startsWith(PREFIX) }
            .forEach { repository.deletePlace(account, it.id) }
        library.collections.map { it.collection }.filter { it.name.startsWith(PREFIX) }
            .forEach { repository.deleteCollection(account, it.id) }
        library.categories.filter { it.name.startsWith(PREFIX) }
            .forEach { repository.deleteCategory(account, it.id) }
        sync.sync(account).getOrThrow()
    }

    fun createPlace(draft: PlaceDraft): String {
        require(draft.name.startsWith(PREFIX))
        return withAccount { account -> repository.savePlace(account, draft).also { sync.sync(account).getOrThrow() } }
    }

    /** Changes the notes of a place in the database of the app, as its screens do. */
    fun editHere(placeId: String, description: String) = withAccount { account ->
        val item = repository.observeLibrary(account).first().places.first { it.id == placeId }
        repository.savePlace(account, item.toDraft().copy(description = description))
    }

    fun createCollection(name: String): String {
        require(name.startsWith(PREFIX))
        return withAccount { repository.saveCollection(it, PlaceCollection(name = name)) }
    }

    fun createCategory(name: String, icon: String, color: String): String {
        require(name.startsWith(PREFIX))
        return withAccount { repository.saveCategory(it, PlaceCategory(name = name, icon = icon, color = color)) }
    }

    /**
     * Changes something on the server as another device would: the app does not know until it syncs. With a counter of
     * its own, or the server would take these changes for changes of the app that it has already seen.
     */
    fun changeElsewhere(type: String, id: String, fields: Map<String, String>) {
        val version = checkNotNull(onServer(id, "${type}s")?.get("version")).jsonPrimitive.long
        push(TripbookMutation(1, type, id, "upsert", version, JsonObject(fields.mapValues { JsonPrimitive(it.value) })))
    }

    fun deleteElsewhere(type: String, id: String) {
        val version = checkNotNull(onServer(id, "${type}s")?.get("version")).jsonPrimitive.long
        push(TripbookMutation(1, type, id, "delete", version, JsonObject(emptyMap())))
    }

    private fun push(vararg mutations: TripbookMutation) = runBlocking {
        val answer = api.push(newId(), mutations.toList())
        check(answer.results.all { it.status == "applied" }) { "The server did not take it: ${answer.results}" }
    }

    /** The place, or the row of another [type], as the server has it. Null if it does not. */
    fun onServer(id: String, type: String = "places"): JsonObject? = runBlocking {
        var cursor = 0L
        var purgedVersion: Long? = null
        var found: JsonObject? = null
        do {
            val page = api.pull(cursor, limit = 500, purgedVersion)
            page.changes[type]?.jsonArray?.map { it.jsonObject }
                ?.firstOrNull { it.getValue("id").jsonPrimitive.content == id }?.let { found = it }
            cursor = page.cursor
            purgedVersion = page.purgedVersion
        } while (page.hasMore)
        found
    }

    /** Puts a photo in a place: the row and its image. [image] is a file of [IMAGES], and without it one is drawn. */
    fun addPhoto(placeId: String, position: Int, image: String) {
        val id = newId()
        val fields = mapOf("placeId" to JsonPrimitive(placeId), "position" to JsonPrimitive(position))
        push(TripbookMutation(1, "photo", id, "upsert", null, JsonObject(fields)))
        runBlocking { api.uploadPhoto(id, pushedImage(image) ?: drawnImage(position), "image/jpeg") }
    }

    /** As when a photo is chosen on the phone, without the picker of the system. */
    fun addPhotoHere(placeId: String): String =
        withAccount { repository.addPlacePhoto(it, placeId, drawnImage(1), "image/jpeg") }

    /** A UUID v7, which is what the server takes. */
    private fun newId(): String {
        val time = "%012x".format(System.currentTimeMillis())
        val rest = UUID.randomUUID().toString()
        return "${time.take(8)}-${time.drop(8)}-7${rest.substring(15)}"
    }

    /** One left on the device with `adb push`, for screenshots that look like something. */
    private fun pushedImage(name: String): ByteArray? {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val output = automation.executeShellCommand("cat $IMAGES/$name.jpg")
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }.takeIf { it.size > MIN_IMAGE }
    }

    private fun drawnImage(seed: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val hue = seed * 47f % 360
        val colors = intArrayOf(
            android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.35f, 0.95f)),
            android.graphics.Color.HSVToColor(floatArrayOf((hue + 40) % 360, 0.6f, 0.55f))
        )
        Canvas(bitmap).drawPaint(
            Paint().apply { shader = LinearGradient(0f, 0f, 0f, 600f, colors, null, Shader.TileMode.CLAMP) }
        )
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    /** Places of the Alps, as in the screens of the design. */
    fun createLibrary() {
        val castles = createCollection("QA_Castles and old towns")
        val lakes = createCollection("QA_Lakes and mountains")
        val swim = createCategory("QA_Swimming", icon = "beach", color = "blue")
        val created = SAMPLES.map { sample ->
            val category = if (sample.category == "swim") swim else sample.category
            val collections = when {
                "castle" in sample.tags -> listOf(castles)
                "lake" in sample.tags -> listOf(lakes)
                else -> emptyList()
            }
            withAccount { account ->
                repository.savePlace(
                    account,
                    PlaceDraft(
                        name = PREFIX + sample.name, locationText = sample.where, latitude = sample.lat,
                        longitude = sample.lon, category = category, rating = sample.rating, tags = sample.tags,
                        status = if (sample.isVisited) PlaceStatus.VISITED else PlaceStatus.PLANNED,
                        description = sample.notes, collectionIds = collections
                    )
                )
            }
        }
        sync()
        created.forEachIndexed { index, id ->
            SAMPLES[index].images.forEachIndexed { position, image -> addPhoto(id, position, image) }
        }
        sync()
    }

    // ==================== Files of the user ====================

    /** The only folder of the user's files the tests touch. */
    const val FOLDER = "QA_Tripbook"

    private fun dav(method: String, path: String, body: ByteArray? = null) = runBlocking {
        val account = checkNotNull(koin.get<AuthRepository>().getCurrentSession())
        val session = koin.get<NextcloudNetworkSession>().requireSession()
        val answer = koin.get<HttpClient>(named(NEXTCLOUD_CLIENT))
            .request("${session.baseUrl}/remote.php/dav/files/${account.username}/$path") {
                this.method = HttpMethod(method)
                headers.append("Authorization", session.authHeader)
                // Makes the folder if it is not there. The client of the app has no method for it.
                headers.append("X-NC-WebDAV-Auto-Mkcol", "1")
                body?.let { setBody(ByteArrayContent(it, ContentType.Image.JPEG)) }
            }
        val isExpected = method == "DELETE" && answer.status.value == 404
        check(answer.status.isSuccess() || isExpected) { "$method $path: ${answer.status}" }
    }

    /** Photos with the date and the place where they were taken, in [FOLDER], and nothing else in it. */
    fun putPhotos(photos: List<Shot>) {
        deleteFolder()
        photos.forEachIndexed(::putPhoto)
    }

    /** One more in [FOLDER], which stays the same one. */
    fun putPhoto(index: Int, shot: Shot) {
        val file = File.createTempFile("qa-photo", ".jpg")
        file.writeBytes(pushedImage(shot.image) ?: drawnImage(index))
        ExifInterface(file).run {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, shot.takenAt)
            setAttribute(ExifInterface.TAG_DATETIME, shot.takenAt)
            setGps(shot.latitude, shot.longitude)
            saveAttributes()
        }
        dav("PUT", "$FOLDER/QA_${"%02d".format(index)}.jpg", file.readBytes())
        file.delete()
    }

    fun deleteFolder() = dav("DELETE", FOLDER)

    /** An album of the Photos app with the first [count] files of [FOLDER]. False if the server has no such app. */
    fun makeAlbum(count: Int): Boolean {
        val made = photosDav("MKCOL", "albums/$ALBUM")
        if (made == 404) return false
        check(made in 200..299 || made == 405) { "The album was not made: $made" }
        repeat(count) { index ->
            val name = "QA_${"%02d".format(index)}.jpg"
            val copied = photosDav("COPY", "albums/$ALBUM/$name", from = "$FOLDER/$name")
            check(copied in 200..299) { "$name did not get into the album: $copied" }
        }
        return true
    }

    fun deleteAlbum() = photosDav("DELETE", "albums/$ALBUM")

    /** Not with the client of the app: it goes on `HttpURLConnection`, which refuses `MKCOL` and `COPY`. */
    private fun photosDav(method: String, path: String, from: String? = null): Int {
        val account = runBlocking { checkNotNull(koin.get<AuthRepository>().getCurrentSession()) }
        val session = runBlocking { koin.get<NextcloudNetworkSession>().requireSession() }
        val dav = "${session.baseUrl}/remote.php/dav"
        val target = "$dav/photos/${account.username}/$path"
        val request = Request.Builder().url(from?.let { "$dav/files/${account.username}/$it" } ?: target)
            .method(method, null).header("Authorization", session.authHeader)
            .apply { if (from != null) header("Destination", target) }.build()
        val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
        return client.newCall(request).execute().use { it.code }
    }

    const val ALBUM = "QA_Tripbook album"

    private fun ExifInterface.setGps(latitude: Double, longitude: Double) {
        fun parts(value: Double): String {
            val seconds = (Math.abs(value) * 3600 * 1000).toLong()
            return "${seconds / 3_600_000}/1,${seconds / 60_000 % 60}/1,${seconds % 60_000}/1000"
        }
        setAttribute(ExifInterface.TAG_GPS_LATITUDE, parts(latitude))
        setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (latitude < 0) "S" else "N")
        setAttribute(ExifInterface.TAG_GPS_LONGITUDE, parts(longitude))
        setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (longitude < 0) "W" else "E")
    }

    /** [takenAt] is as the cameras write it: `2026:07:10 09:30:00`. */
    class Shot(val image: String, val takenAt: String, val latitude: Double, val longitude: Double)

    /** Two stops of a trip: a castle in the morning and a town the day after. */
    val SHOTS = listOf(
        Shot("neusch-l", "2026:07:10 09:30:00", 47.5576, 10.7498), Shot("n0", "2026:07:10 09:50:00", 47.5578, 10.7500),
        Shot("n1", "2026:07:10 10:20:00", 47.5574, 10.7495), Shot("n2", "2026:07:10 11:00:00", 47.5577, 10.7499),
        Shot("n3", "2026:07:10 11:45:00", 47.5576, 10.7497), Shot("salz", "2026:07:11 09:40:00", 47.7981, 13.0465),
        Shot("s0", "2026:07:11 10:10:00", 47.7983, 13.0467), Shot("s1", "2026:07:11 11:00:00", 47.7979, 13.0463),
        Shot("s2", "2026:07:11 11:55:00", 47.7982, 13.0466),
    )

    fun importPhotos(tripId: String) = withAccount { account ->
        val folder = koin.get<TripbookOnlineRepository>().folders(account, "").first { it.name == FOLDER }
        koin.get<TripbookOnlineRepository>().importPhotos(account, tripId, PhotoSource.Folder(folder))
    }

    fun createTrip(name: String, start: String? = null, end: String? = null): String {
        require(name.startsWith(PREFIX))
        return withAccount { repository.saveTrip(it, TripDraft(name = name, startDate = start, endDate = end)) }
    }

    fun createStop(draft: StopDraft): String = withAccount { repository.saveStop(it, draft) }

    fun trip(tripId: String): TripDetails =
        withAccount { account -> repository.observeTrips(account).first().first { it.trip.id == tripId } }

    fun tripId(name: String): String = withAccount { account ->
        val trip = repository.observeTrips(account).first().firstOrNull { it.trip.name == name }
        checkNotNull(trip) { "No trip $name" }.trip.id
    }

    /** Only the ones of the tests. */
    fun tripCount(): Int =
        withAccount { account -> repository.observeTrips(account).first().count { it.trip.name.startsWith(PREFIX) } }

    /** Two trips over the places of [createLibrary]: one that is still to come, and one with notes and places. */
    fun createTrips() {
        val alps = createTrip("QA_Alpine Lakes & Castles", "2026-07-10", "2026-07-13")
        sync()
        putPhotos(SHOTS)
        importPhotos(alps)
        // The stops the server has made out of the photos, each at its place.
        val notes = listOf(
            "Walked up to **Marienbrücke** for the classic view over the gorge before the 11:00 guided tour.",
            "Took the funicular up to **Hohensalzburg Fortress**."
        )
        trip(alps).stops.zip(notes).forEach { (stop, note) ->
            val place = checkNotNull(stop.suggestedPlace) { "No place is suggested for a stop" }
            createStop(StopDraft(id = stop.id, tripId = alps, placeId = place.id, note = note))
        }
        createStop(StopDraft(tripId = alps, date = "2026-07-12", placeId = placeId("QA_Hallstatt")))
        createStop(StopDraft(tripId = alps, date = "2026-07-13", placeId = placeId("QA_Lake Bled")))
        withAccount { account ->
            repository.setTripNotes(
                account, alps, "Four-day road trip from Munich through Bavaria, the Salzkammergut and Slovenia.\n\n" +
                    "- [x] Book **Neuschwanstein** timed tickets online\n- [ ] Arrive in Hallstatt before 10:00",
                before = ""
            )
            repository.setDayNote(account, alps, "2026-07-10", "Left Munich at 08:00 via the A95.", before = "")
        }
        val coast = createTrip("QA_Dolomites & Ligurian Coast", "2027-06-14", "2027-06-17")
        createStop(
            StopDraft(
                tripId = coast, date = "2027-06-14", name = "Rifugio Auronzo", latitude = 46.6124, longitude = 12.2945
            )
        )
        createStop(
            StopDraft(tripId = coast, date = "2027-06-15", name = "Verona", latitude = 45.4384, longitude = 10.9916)
        )
        createStop(
            StopDraft(tripId = coast, date = "2027-06-16", name = "Vernazza", latitude = 44.1349, longitude = 9.6840)
        )
        sync()
    }

    private class Sample(
        val name: String, val where: String, val lat: Double, val lon: Double, val category: String,
        val isVisited: Boolean, val rating: Int?, val tags: List<String>,
        val images: List<String>, val notes: String = ""
    )

    private val SAMPLES = listOf(
        Sample(
            "Neuschwanstein Castle", "Schwangau, Germany", 47.5576, 10.7498, "tour", true, 5, listOf("castle", "alps"),
            listOf("neusch-l", "n0", "n1"),
            "Nineteenth-century palace on a rugged hill above the Alpine foothills.\n\n" +
                "- Tours are guided and timed\n- **Marienbrücke** has the classic view"
        ),
        Sample(
            "Salzburg Old Town", "Salzburg, Austria", 47.7981, 13.0465, "tour",
            true, 4, listOf("castle"), listOf("salz")
        ),
        Sample(
            "Hallstatt", "Upper Austria, Austria", 47.5622, 13.6493, "place",
            true, 5, listOf("lake", "village"), listOf("hall-l")
        ),
        Sample("Lake Bled", "Bled, Slovenia", 46.3636, 14.0938, "swim", false, null, listOf("lake"), listOf("bled")),
        Sample(
            "Tre Cime di Lavaredo", "Dolomites, Italy", 46.6187, 12.3028, "route",
            false, null, listOf("hiking"), listOf("cime")
        ),
        Sample(
            "Cinque Terre", "Vernazza, Italy", 44.1349, 9.6840, "route",
            false, null, listOf("coast", "hiking"), listOf("cinque-l")
        ),
        Sample(
            "Rhine Falls", "Neuhausen, Switzerland", 47.6779, 8.6156, "general",
            true, 4, listOf("landmark"), listOf("rhine")
        ),
        Sample(
            "Prague Old Town", "Prague, Czechia", 50.0870, 14.4208, "hotel",
            false, null, listOf("castle"), listOf("prague")
        ),
        Sample(
            "No photo and a rather long name to see where it is cut", "", 48.1374, 11.5755, "general",
            false, 3, emptyList(), emptyList()
        ),
    )

    const val IMAGES = "/data/local/tmp/tripbook-qa"
    private const val MIN_IMAGE = 1_000
}
