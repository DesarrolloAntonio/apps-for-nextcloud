package com.desarrollodroide.nextcloudapps.network.ktor.api.tasks

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedTask
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** With what a real Nextcloud answered. */
class KtorTaskListsApiTest {

    private val sent = mutableListOf<HttpRequestData>()

    private fun api(
        vararg answers: String,
        status: HttpStatusCode = HttpStatusCode.MultiStatus,
        server: String = "https://cloud.example.com"
    ): KtorTaskListsApi {
        val left = answers.toMutableList()
        val client = HttpClient(MockEngine { request -> sent += request; respond(left.removeAt(0), status) })
        return KtorTaskListsApi(client) { SessionInfo(server, "ana@example.com", "pw", "Basic x") }
    }

    private fun HttpRequestData.text() = (body as TextContent).text

    private val home = "/remote.php/dav/calendars/ana/"
    private val list = "${home}garden/"

    @Test
    fun `a new list only holds tasks and its name may have anything`() = runTest {
        val path = api("", status = HttpStatusCode.Created)
            .createList("/dav/calendars/ana/", NewTaskList("0f1e-2d3c", "Bread & <butter>", "#1D4E4A"))

        assertEquals("MKCOL", sent.single().method.value)
        assertEquals("/dav/calendars/ana/0f1e-2d3c/", sent.single().url.encodedPath)
        assertEquals(path, sent.single().url.encodedPath)
        assertContains(sent.single().text(), "<d:displayname>Bread &amp; &lt;butter&gt;</d:displayname>")
        assertContains(sent.single().text(), "<c:comp name=\"VTODO\"/>")
        assertFalse("VEVENT" in sent.single().text())
    }

    /** The first answer was lost, and by now the user has thought of a better name. */
    @Test
    fun `a list that is there already is left as it is asked for now`() = runTest {
        var change = HttpStatusCode.MultiStatus
        val client = HttpClient(MockEngine { request ->
            sent += request
            respond(TAKEN, if (request.method.value == "MKCOL") HttpStatusCode.MethodNotAllowed else change)
        })
        val api = KtorTaskListsApi(client) { SessionInfo("https://example.com", "ana", "pw", "Basic x") }
        val list = NewTaskList("1", "Bread & butter", "#1D4E4A")

        assertEquals("/dav/calendars/ana/1/", api.createList("/dav/calendars/ana/", list))

        assertEquals(listOf("MKCOL", "PROPPATCH"), sent.map { it.method.value })
        assertEquals(1, sent.map { it.url.encodedPath }.toSet().size)
        assertContains(sent.last().text(), "<d:displayname>Bread &amp; butter</d:displayname>")
        assertContains(sent.last().text(), "#1D4E4A")

        // Somebody in between that does not know either of them.
        change = HttpStatusCode.MethodNotAllowed
        assertEquals(405, assertFailsWith<HttpException> { api.createList("/dav/calendars/ana/", list) }.statusCode)
    }

    @Test
    fun `the look and the place of a list change without touching the rest`() = runTest {
        api(TAKEN).editList(list, "Bread & butter", "#1D4E4A")
        api(TAKEN).orderList(list, 4)

        assertEquals(listOf("PROPPATCH", "PROPPATCH"), sent.map { it.method.value })
        assertContains(sent[0].text(), "<d:displayname>Bread &amp; butter</d:displayname><a:calendar-color>#1D4E4A<")
        assertFalse("calendar-order" in sent[0].text())
        assertContains(sent[1].text(), "<a:calendar-order>4</a:calendar-order>")
    }

    /** It answers that all went well, and inside that it did not. */
    @Test
    fun `a change the server does not take is not taken for done`() = runTest {
        val refused = TAKEN.replace("200 OK", "403 Forbidden")

        assertEquals(403, assertFailsWith<HttpException> { api(refused).editList(list, "a", "#1D4E4A") }.statusCode)
    }

    @Test
    fun `who sees a list is read`() = runTest {
        val sharees = api(
            answer(
                list,
                "<oc:invite>" +
                    invited("principal:principals/users/luis", "Luis Pérez", "read-write") +
                    invited("principal:principals/groups/the%20house", "", "read") +
                    invited("principal:principals/circles/x1", "Friends", "read") + "</oc:invite>"
            )
        ).getSharees(list)

        assertEquals(
            listOf(
                ListSharee("principal:principals/users/luis", "Luis Pérez", ListSharee.Kind.PERSON, canWrite = true),
                ListSharee("principal:principals/groups/the house", "the house", ListSharee.Kind.GROUP),
                ListSharee("principal:principals/circles/x1", "Friends", ListSharee.Kind.TEAM)
            ),
            sharees
        )
        assertEquals("0", sent.single().headers["Depth"])
    }

    @Test
    fun `a list is shared to read or to write and stops being so`() = runTest {
        val luis = ListSharee("principal:principals/users/luis", "Luis", ListSharee.Kind.PERSON)
        val api = api("", "", "", status = HttpStatusCode.OK)

        api.share(list, luis)
        api.share(list, luis.copy(canWrite = true))
        api.stopSharing(list, luis.id)

        assertTrue(sent.all { it.method.value == "POST" && it.url.encodedPath == list })
        val href = "<d:href>principal:principals/users/luis</d:href>"
        assertContains(sent[0].text(), "<o:set>$href</o:set>")
        assertContains(sent[1].text(), "<o:set>$href<o:read-write/></o:set>")
        assertContains(sent[2].text(), "<o:remove>$href</o:remove>")
    }

    @Test
    fun `people groups and teams are found and not the user nor the rooms`() = runTest {
        fun found(path: String, name: String, type: String) = "<d:response>" +
            "<d:href>/nc/remote.php/dav/principals/$path/</d:href><d:propstat><d:prop><d:displayname>$name</d:displayname>" +
            "<x1:calendar-user-type xmlns:x1=\"urn:ietf:params:xml:ns:caldav\">$type</x1:calendar-user-type></d:prop>" +
            "<d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
        val people = "<d:multistatus xmlns:d=\"DAV:\">" + found("users/ana", "Ana", "INDIVIDUAL") +
            found("users/luis%20p", "Luis", "INDIVIDUAL") + found("groups/admin", "admin", "GROUP") +
            found("calendar-rooms/a", "Attic", "ROOM") + "</d:multistatus>"
        val teams = """{"ocs":{"meta":{"status":"ok"},"data":{"exact":{"users":[],"circles":[]},"users":[],
            "circles":[{"label":"Friends","value":{"shareType":7,"shareWith":"x1"}}]}}}"""

        val result = api(people, teams, server = "https://example.com/nc")
            .findPeople("/nc/remote.php/dav/calendars/ana/", "a & b")

        assertEquals(
            listOf(
                ListSharee("principal:principals/users/luis p", "Luis", ListSharee.Kind.PERSON),
                ListSharee("principal:principals/groups/admin", "admin", ListSharee.Kind.GROUP),
                ListSharee("principal:principals/circles/x1", "Friends", ListSharee.Kind.TEAM)
            ),
            result
        )
        assertContains(sent[0].text(), "<d:match>a &amp; b</d:match>")
        assertEquals("a & b", sent[1].url.parameters["search"])
        assertEquals("principals", sent[1].url.parameters["itemType"])
    }

    @Test
    fun `without teams the people are found all the same`() = runTest {
        val none = "<d:multistatus xmlns:d=\"DAV:\"/>"

        assertEquals(emptyList(), api(none, "<html>").findPeople(home, "a"))
        assertEquals(emptyList(), api(none, """{"ocs":{"data":[]}}""").findPeople(home, "a"))
    }

    @Test
    fun `the trash bin has tasks and lists`() = runTest {
        val collections = "<d:multistatus $NAMES>" +
            entry("${home}garden/", "<d:resourcetype><d:collection/><cal:calendar/></d:resourcetype>") +
            entry(
                "${home}old/",
                "<d:resourcetype><d:collection/><x2:deleted-calendar/></d:resourcetype>" +
                    "<d:displayname>Old one</d:displayname><x1:calendar-color>#00ff00</x1:calendar-color>" +
                    "<x2:deleted-at>2026-12-29T15:44:08+00:00</x2:deleted-at><cal:supported-calendar-component-set>" +
                    "<cal:comp name=\"VTODO\"/></cal:supported-calendar-component-set>"
            ) +
            entry(
                "${home}trips/",
                "<d:resourcetype><d:collection/><x2:deleted-calendar/></d:resourcetype>" +
                    "<cal:supported-calendar-component-set><cal:comp name=\"VEVENT\"/>" +
                    "</cal:supported-calendar-component-set>"
            ) +
            entry(
                "${home}trashbin/",
                "<d:resourcetype><d:collection/><x2:trash-bin/></d:resourcetype>" +
                    "<x2:trash-bin-retention-duration>2592000</x2:trash-bin-retention-duration>"
            ) + "</d:multistatus>"
        val tasks = "<d:multistatus $NAMES>" + entry(
            "${home}trashbin/objects/411.ics",
            "<x2:deleted-at>2026-12-29T15:43:50+00:00</x2:deleted-at><x2:calendar-uri>garden</x2:calendar-uri>" +
                "<cal:calendar-data>BEGIN:VCALENDAR</cal:calendar-data>"
        ) + "</d:multistatus>"

        val trash = api(collections, tasks).getTrash(home)

        assertEquals(
            listOf(RemoteTrashedList("${home}old/", "Old one", "#00ff00", "2026-12-29T15:44:08+00:00")), trash.lists
        )
        assertEquals(
            listOf(
                RemoteTrashedTask(
                    "${home}trashbin/objects/411.ics", "BEGIN:VCALENDAR", "garden", "2026-12-29T15:43:50+00:00"
                )
            ),
            trash.tasks
        )
        assertEquals(2_592_000L to true, trash.keptSeconds to trash.isThere)
        assertEquals("${home}trashbin/objects", sent.last().url.encodedPath)
    }

    @Test
    fun `a server without a trash bin says so`() = runTest {
        val collections = "<d:multistatus $NAMES>" +
            entry(list, "<d:resourcetype><d:collection/></d:resourcetype>") + "</d:multistatus>"

        assertFalse(api(collections).getTrash(home).isThere)
    }

    @Test
    fun `what was deleted comes back or goes for good`() = runTest {
        val api = api("", "", status = HttpStatusCode.Created, server = "https://example.com/nc")

        api.restore("/nc$home", "/nc${home}trashbin/objects/411.ics")
        api.deleteForGood("/nc${home}trashbin/objects/411.ics")

        assertEquals(listOf("MOVE", "DELETE"), sent.map { it.method.value })
        assertEquals("https://example.com/nc${home}trashbin/restore/file", sent[0].headers["Destination"])
        assertEquals("1", sent[1].headers["X-NC-CalDAV-No-Trashbin"])
    }

    @Test
    fun `the calendar of the web is only told if the user has it`() = runTest {
        fun apps(vararg ids: String) =
            """{"ocs":{"data":[${ids.joinToString { """{"id":"$it","app":"$it"}""" }}]}}"""
        val server = "https://example.com/nc"

        assertEquals(
            "https://example.com/nc/index.php/apps/calendar/dayGridMonth/2026-12-28",
            api(apps("files", "calendar"), status = HttpStatusCode.OK, server = server).getCalendarAddress("2026-12-28")
        )
        assertNull(api(apps("files"), status = HttpStatusCode.OK, server = server).getCalendarAddress("2026-12-28"))
    }

    private fun answer(path: String, properties: String) =
        "<d:multistatus $NAMES>${entry(path, properties)}</d:multistatus>"

    private fun entry(path: String, properties: String) = "<d:response><d:href>$path</d:href><d:propstat><d:prop>" +
        "$properties</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"

    private fun invited(id: String, name: String, access: String) = "<oc:user><d:href>$id</d:href>" +
        "<oc:common-name>$name</oc:common-name><oc:invite-accepted/><oc:access><oc:$access/></oc:access></oc:user>"

    private companion object {
        const val NAMES = "xmlns:d=\"DAV:\" xmlns:cal=\"urn:ietf:params:xml:ns:caldav\" " +
            "xmlns:oc=\"http://owncloud.org/ns\" xmlns:x1=\"http://apple.com/ns/ical/\" " +
            "xmlns:x2=\"http://nextcloud.com/ns\""

        /** What it answers to a change of a list. */
        const val TAKEN = "<?xml version=\"1.0\"?>\n<d:multistatus $NAMES><d:response>" +
            "<d:href>/remote.php/dav/calendars/ana/garden</d:href><d:propstat><d:prop><d:displayname/>" +
            "<x1:calendar-color/></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"
    }
}
