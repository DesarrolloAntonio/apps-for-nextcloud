package com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.network.api.tripbook.PhotoImportRequest
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KtorTripbookOnlineApiTest {

    private val requests = mutableListOf<HttpRequestData>()

    private var timesAskedWhoTheyAre = 0

    private fun api(answer: String, session: SessionInfo = this.session): KtorTripbookOnlineApi {
        val engine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("/cloud/user")) {
                timesAskedWhoTheyAre++
                respond(ocs("""{"id":"ana","email":"ana@example.com"}"""))
            } else {
                requests += request
                respond(answer)
            }
        }
        val client = HttpClient(engine) { install(HttpTimeout) }
        return KtorTripbookOnlineApi(client, DavRequests(client, { session }, Logger)) { session }
    }

    /** They sign in with their e-mail, which is not what their folders are named with. */
    private var session = SessionInfo("https://cloud.example.com", "ana@example.com", "password", "Basic abc")

    private fun ocs(data: String) = """{"ocs":{"meta":{"status":"ok"},"data":$data}}"""
    private suspend fun sent() = requests.single().body.toByteArray().decodeToString()

    @Test
    fun `the albums are the folders of the user without their own one`() = runTest {
        val albums = api(
            """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns" xmlns:oc="http://owncloud.org/ns" xmlns:nc="http://nextcloud.org/ns">
<d:response><d:href>/remote.php/dav/photos/ana/albums/</d:href><d:propstat><d:prop/><d:status>HTTP/1.1 200 OK</d:status></d:propstat><d:propstat><d:prop><nc:nbItems/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response>
<d:response><d:href>/remote.php/dav/photos/ana/albums/Verano%20%26%20mar/</d:href><d:propstat><d:prop><nc:nbItems>24</nc:nbItems></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
<d:response><d:href>/remote.php/dav/photos/ana/albums/Alpes/</d:href><d:propstat><d:prop><nc:nbItems>3</nc:nbItems></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
</d:multistatus>"""
        ).albums()
        assertEquals(listOf(PhotoAlbum("Alpes", 3), PhotoAlbum("Verano & mar", 24)), albums)
        val request = requests.single()
        assertEquals("PROPFIND" to "1", request.method.value to request.headers["Depth"])
        assertTrue(request.url.encodedPath.startsWith("/remote.php/dav/photos/ana/"), request.url.encodedPath)
        assertTrue(sent().contains("<nc:nbItems/>"))
    }

    @Test
    fun `another link is asked for without touching what is seen`() = runTest {
        val share = api(ocs("""{"url":"https://cloud.example.com/s/new","showNotes":true}""")).renewShare("t")
        assertEquals("https://cloud.example.com/s/new" to true, share.url to share.showNotes)
        assertEquals("PUT" to """{"regenerate":true}""", requests.single().method.value to sent())
    }

    @Test
    fun `the file of a trip is taken as it comes`() = runTest {
        assertEquals("<gpx/>", api("<gpx/>").gpx("t"))
        assertEquals("/ocs/v2.php/apps/tripbook/api/v1/trips/t/gpx", requests.single().url.encodedPath)
    }

    @Test
    fun `a photo of a trip is asked for by its id`() = runTest {
        api(ocs("{}")).addTripPhoto("p", "photo")
        assertEquals("/ocs/v2.php/apps/tripbook/api/v1/places/p/photos/from-trip", requests.single().url.encodedPath)
        assertEquals("""{"tripPhotoId":"photo"}""", sent())
    }

    @Test
    fun `the server is only asked who the user is if the session does not know`() = runTest {
        val nothing = """<d:multistatus xmlns:d="DAV:"></d:multistatus>"""

        api(nothing, session.copy(userId = "ana")).albums()
        assertEquals(0, timesAskedWhoTheyAre)
        api(nothing).albums()
        assertEquals(1, timesAskedWhoTheyAre)

        assertEquals(List(2) { "/remote.php/dav/photos/ana/albums/" }, requests.map { it.url.encodedPath })
    }

    @Test
    fun `only folders can be chosen and each one knows its path`() = runTest {
        val folders = api(
            """<D:multistatus xmlns:D="DAV:" xmlns:o="http://owncloud.org/ns">
<D:response><D:href>/remote.php/dav/files/ana/Photos/</D:href><D:propstat><D:prop><o:fileid>1</o:fileid><D:resourcetype><D:collection/></D:resourcetype></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>
<D:response><D:href>/remote.php/dav/files/ana/Photos/2026/</D:href><D:propstat><D:prop><o:fileid>42</o:fileid><D:resourcetype><D:collection/></D:resourcetype></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>
<D:response><D:href>/remote.php/dav/files/ana/Photos/a.jpg</D:href><D:propstat><D:prop><o:fileid>43</o:fileid><D:resourcetype/></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>
</D:multistatus>"""
        ).folders("Photos")
        assertEquals(listOf(PhotoFolder(42, "2026", "Photos/2026")), folders)
    }

    @Test
    fun `a server in a folder is asked in that folder`() = runTest {
        session = session.copy(baseUrl = "https://example.com/nc")
        val folders = api(
            """<d:multistatus xmlns:d="DAV:" xmlns:oc="http://owncloud.org/ns">
<d:response><d:href>/nc/remote.php/dav/files/ana/</d:href><d:propstat><d:prop><oc:fileid>1</oc:fileid><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
<d:response><d:href>/nc/remote.php/dav/files/ana/Photos/</d:href><d:propstat><d:prop><oc:fileid>42</oc:fileid><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
</d:multistatus>"""
        ).folders("")

        assertEquals("https://example.com/nc/remote.php/dav/files/ana/", requests.single().url.toString())
        assertEquals(listOf(PhotoFolder(42, "Photos", "Photos")), folders)
    }

    @Test
    fun `an import says one source and nothing of the others`() = runTest {
        val result = api(ocs("""{"added":3,"restored":0,"skipped":1,"trip":{}}""")).importPhotos("t", PhotoImportRequest(folderId = 42))
        assertEquals(3 to 1, result.added to result.skipped)
        assertEquals("""{"folderId":42}""", sent())
    }

    @Test
    fun `a trip without a link has none`() = runTest {
        assertNull(api(ocs("null")).share("t"))
        requests.clear()
        val saved = api(ocs("""{"tripId":"t","token":"x","url":"https://cloud.example.com/s/x","showNotes":false}"""))
            .saveShare("t", TripShare(showNotes = false))
        assertEquals("https://cloud.example.com/s/x" to false, saved.url to saved.showNotes)
        assertTrue(sent().contains(""""showNotes":false""") && sent().contains(""""showMap":true"""), sent())
    }

    @Test
    fun `a home that is taken away is sent as null`() = runTest {
        api(ocs("{}")).setHome(null)
        assertEquals("""{"home":null}""", sent())
    }

    @Test
    fun `a draft that is still being made has nothing yet`() = runTest {
        val running = api(ocs("""{"status":"running","draft":null,"sources":[]}""")).autofill("d")
        assertEquals(AutofillStatus.RUNNING to null, running.status to running.draft)
    }
}
