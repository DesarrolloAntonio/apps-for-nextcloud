package com.desarrollodroide.nextcloudapps.network.ktor.api.tasks

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListTokenRefusedException
import com.desarrollodroide.nextcloudapps.network.dav.DavSamples
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** With what a real Nextcloud answered: see [DavSamples]. */
class KtorTasksApiTest {

    private val sent = mutableListOf<HttpRequestData>()

    private fun api(
        vararg answers: String,
        status: HttpStatusCode = HttpStatusCode.MultiStatus,
        server: String = "https://cloud.example.com"
    ): KtorTasksApi {
        val left = answers.toMutableList()
        val client = HttpClient(MockEngine { request -> sent += request; respond(left.removeAt(0), status) })
        return KtorTasksApi(client) { SessionInfo(server, "ana@example.com", "pw", "Basic x") }
    }

    private fun HttpRequestData.text() = (body as TextContent).text

    private val list = "/remote.php/dav/calendars/ana/home/"

    @Test
    fun `the calendars are looked for and not guessed from the name to sign in with`() = runTest {
        val home = """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
            <d:response><d:href>/x</d:href>
            <d:propstat><d:prop>
                <c:calendar-home-set><d:href>/remote.php/dav/calendars/ana/</d:href></c:calendar-home-set>
            </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""

        assertEquals("/remote.php/dav/calendars/ana/", api(DavSamples.PRINCIPAL, home).findHome())

        assertEquals(
            listOf("/remote.php/dav/", "/remote.php/dav/principals/users/ana/"),
            sent.map { it.url.encodedPath }
        )
        assertTrue(sent.all { it.method.value == "PROPFIND" && it.headers["Depth"] == "0" })
        assertTrue(sent.all { it.headers["Authorization"] == "Basic x" })
    }

    @Test
    fun `a server in a folder is asked in that folder`() = runTest {
        val api = api(DavSamples.PRINCIPAL.replace("/remote.php", "/nc/remote.php"), server = "https://example.com/nc")

        runCatching { api.findHome() }

        assertEquals(
            listOf(
                "https://example.com/nc/remote.php/dav/",
                "https://example.com/nc/remote.php/dav/principals/users/ana/"
            ),
            sent.map { it.url.toString() }
        )
    }

    @Test
    fun `only the calendars that hold tasks are lists`() = runTest {
        val lists = api(DavSamples.LISTS).getLists("/remote.php/dav/calendars/luis/")

        assertEquals(
            RemoteTaskList(
                path = "/remote.php/dav/calendars/luis/trip_shared_by_ana/",
                name = "trip",
                color = "#7A2F0C",
                order = 0,
                canWrite = false,
                ownerName = "Ana",
                token = "http://sabre.io/ns/sync/3"
            ),
            // The sample was asked for without the name of the owner, and the server puts it in the list.
            lists.single().copy(ownerName = "Ana", name = lists.single().name.removeSuffix(" (Ana)"))
        )
        assertEquals("1", sent.single().headers["Depth"])
    }

    private fun aList(
        path: String = "/dav/calendars/ana/a/", name: String = "A", owner: String = "ana", extra: String = "",
        type: String = "", holds: String = "VTODO", privileges: String = "write"
    ) = """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:a="http://apple.com/ns/ical/"
        xmlns:nc="http://nextcloud.com/ns" xmlns:cs="http://calendarserver.org/ns/"><d:response><d:href>$path</d:href>
        <d:propstat><d:prop><d:resourcetype><d:collection/><c:calendar/>$type</d:resourcetype>
        <d:displayname>$name</d:displayname><d:owner><d:href>/dav/principals/users/$owner/</d:href></d:owner>
        <c:supported-calendar-component-set><c:comp name="VEVENT"/><c:comp name="$holds"/>
        </c:supported-calendar-component-set>
        <d:current-user-privilege-set><d:privilege><d:$privileges/></d:privilege></d:current-user-privilege-set>$extra
        </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>"""

    private suspend fun listsOf(answer: String) = api(answer).getLists("/dav/calendars/ana/")

    @Test
    fun `an own list has no owner to tell`() = runTest {
        val own = listsOf(aList(name = "A (Ana)", extra = "<nc:owner-displayname>Ana</nc:owner-displayname>")).single()

        assertEquals(null, own.ownerName)
        assertEquals("A (Ana)", own.name)
        assertTrue(own.canWrite)
    }

    @Test
    fun `the name of a shared list does not repeat who shares it`() = runTest {
        val shared = listsOf(
            aList(
                name = "Groceries (Luis P.)", owner = "luis",
                extra = "<nc:owner-displayname>Luis P.</nc:owner-displayname>"
            )
        ).single()

        assertEquals("Groceries", shared.name)
        assertEquals("Luis P.", shared.ownerName)
    }

    @Test
    fun `being able to change how a list is seen is not being able to write in it`() = runTest {
        assertFalse(listsOf(aList(privileges = "write-properties")).single().canWrite)
        assertTrue(listsOf(aList(privileges = "write-content")).single().canWrite)
    }

    @Test
    fun `boards of Deck and subscriptions and deleted calendars are not lists`() = runTest {
        assertEquals(1, listsOf(aList()).size)
        assertEquals(0, listsOf(aList(path = "/dav/calendars/ana/app-generated--deck--board-12/")).size)
        assertEquals(0, listsOf(aList(type = "<cs:subscribed/>")).size)
        assertEquals(0, listsOf(aList(type = "<nc:deleted-calendar/>")).size)
        assertEquals(0, listsOf(aList(holds = "VJOURNAL")).size)
    }

    @Test
    fun `a color is read with or without its alpha and nothing else`() = runTest {
        suspend fun colorOf(value: String) =
            listsOf(aList(extra = "<a:calendar-color>$value</a:calendar-color>")).single().color

        assertEquals("#4E93CF", colorOf("#4E93CF"))
        assertEquals("#4E93CF", colorOf("#4E93CFFF"))
        assertEquals(null, colorOf("blue"))
    }

    @Test
    fun `the changes tell what to ask for and what is gone`() = runTest {
        val changes = api(DavSamples.CHANGES).getChanges(list, "http://sabre.io/ns/sync/2")

        assertEquals(2, changes.changed.size)
        assertEquals("\"593e899dca45c4b99bbafc8dde5dd3e4\"", changes.changed.first().etag)
        assertEquals(emptyList(), changes.gone)
        assertEquals("http://sabre.io/ns/sync/4", changes.token)
        assertTrue(changes.complete)
        assertEquals("REPORT", sent.single().method.value)
        assertContains(sent.single().text(), "<d:sync-token>http://sabre.io/ns/sync/2</d:sync-token>")
        // On a first time the server refuses it, and later it would lose what does not fit.
        assertFalse("limit" in sent.single().text())
    }

    @Test
    fun `the events of a calendar that also has tasks are not asked for`() = runTest {
        val mixed = DavSamples.CHANGES.replaceFirst("component=vtodo", "component=vevent")

        assertEquals(1, api(mixed).getChanges(list, "t").changed.size)
    }

    @Test
    fun `a task deleted and put back is told as gone`() = runTest {
        val changes = api(DavSamples.CHANGES_DELETED_AND_BACK).getChanges(list, "t")

        assertEquals(emptyList(), changes.changed)
        assertEquals(2, changes.gone.size)
    }

    @Test
    fun `an answer that was cut says so and the list is not one of its tasks`() = runTest {
        val cut = DavSamples.CHANGES.replace(
            " <d:sync-token>",
            "<d:response><d:href>$list</d:href><d:status>HTTP/1.1 507 Insufficient Storage</d:status>" +
                "</d:response><d:sync-token>"
        )

        val changes = api(cut).getChanges(list, "t")

        assertFalse(changes.complete)
        assertEquals(2, changes.changed.size)
        assertEquals(emptyList(), changes.gone)
    }

    @Test
    fun `a token the server does not know is told apart from having no permission`() = runTest {
        assertFailsWith<TaskListTokenRefusedException> {
            api(DavSamples.TOKEN_REFUSED, status = HttpStatusCode.Forbidden).getChanges(list, "t")
        }
        val refused = assertFailsWith<HttpException> {
            api("<d:error xmlns:d=\"DAV:\"/>", status = HttpStatusCode.Forbidden).getChanges(list, "t")
        }
        assertEquals(403, refused.statusCode)
    }

    @Test
    fun `a task that does not exist is left out`() = runTest {
        val tasks = api(DavSamples.MULTIGET).getTasks(list, listOf("${list}a&b.ics", "${list}none.ics"))

        assertTrue(tasks.single().ics.startsWith("BEGIN:VCALENDAR"))
        assertContains(tasks.single().ics, "SUMMARY:Buy milk")
        assertContains(sent.single().text(), "<d:href>${list}a&amp;b.ics</d:href>")
    }

    @Test
    fun `asking for no tasks asks for nothing`() = runTest {
        assertEquals(emptyList(), api().getTasks(list, emptyList()))
        assertEquals(0, sent.size)
    }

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
            respond("", if (request.method.value == "MKCOL") HttpStatusCode.MethodNotAllowed else change)
        })
        val api = KtorTasksApi(client) { SessionInfo("https://example.com", "ana", "pw", "Basic x") }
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

    private fun answering(status: HttpStatusCode, vararg headers: Pair<String, String>): KtorTasksApi {
        val client = HttpClient(MockEngine { request ->
            sent += request
            respond("", status, headersOf(*headers.map { (name, value) -> name to listOf(value) }.toTypedArray()))
        })
        return KtorTasksApi(client) { SessionInfo("https://example.com/nc", "ana", "pw", "Basic x") }
    }

    @Test
    fun `a new task never takes the place of another`() = runTest {
        answering(HttpStatusCode.Created, "ETag" to "\"a\"").saveTask("${list}a.ics", "BEGIN:VCALENDAR", etag = null)

        val request = sent.single()
        assertEquals("PUT" to "https://example.com${list}a.ics", request.method.value to request.url.toString())
        assertEquals("*" to null, request.headers["If-None-Match"] to request.headers["If-Match"])
        assertEquals("BEGIN:VCALENDAR", request.text())
        assertEquals("text/calendar; charset=UTF-8", request.body.contentType.toString())
    }

    @Test
    fun `a change only takes the place of the version it was made on`() = runTest {
        answering(HttpStatusCode.NoContent).saveTask("${list}a.ics", "x", etag = "\"1\"")
        answering(HttpStatusCode.NoContent).deleteTask("${list}a.ics", etag = "\"2\"")

        assertEquals(listOf("\"1\"", "\"2\""), sent.map { it.headers["If-Match"] })
        assertEquals(listOf("PUT", "DELETE"), sent.map { it.method.value })
        assertTrue(sent.none { "If-None-Match" in it.headers })
    }

    @Test
    fun `the version is told without what is added on the way`() = runTest {
        suspend fun version(vararg headers: Pair<String, String>) =
            answering(HttpStatusCode.NoContent, *headers).saveTask("${list}a.ics", "x", null)

        assertEquals("\"a\"", version("ETag" to "\"a\""))
        assertEquals("\"a\"", version("ETag" to "W/\"a-gzip\""))
        assertEquals("\"b\"", version("ETag" to "\"a-gzip\"", "OC-ETag" to "\"b\""))
        assertEquals(null, version())
        assertEquals(null, version("ETag" to "\"\""))
    }

    @Test
    fun `a task is moved without taking the place of another`() = runTest {
        answering(HttpStatusCode.Created).moveTask("${list}a.ics", "/nc/remote.php/dav/calendars/ana/lab/a.ics")

        val headers = sent.single().headers
        assertEquals("MOVE", sent.single().method.value)
        assertEquals("https://example.com/nc/remote.php/dav/calendars/ana/lab/a.ics", headers["Destination"])
        assertEquals("F", headers["Overwrite"])
    }

    @Test
    fun `what the server refuses says with which status`() = runTest {
        val api = answering(HttpStatusCode.PreconditionFailed)

        assertEquals(412, assertFailsWith<HttpException> { api.saveTask("${list}a", "x", null) }.statusCode)
        assertEquals(412, assertFailsWith<HttpException> { api.deleteTask("${list}a", null) }.statusCode)
        assertEquals(412, assertFailsWith<HttpException> { api.moveTask("${list}a", "${list}b") }.statusCode)
    }

    @Test
    fun `the page of a public wifi is not taken for a change that is done`() = runTest {
        val api = answering(HttpStatusCode.OK, "ETag" to "\"page\"")

        assertEquals(503, assertFailsWith<HttpException> { api.saveTask("${list}a", "x", null) }.statusCode)
        assertEquals(503, assertFailsWith<HttpException> { api.deleteTask("${list}a", null) }.statusCode)
        assertEquals(503, assertFailsWith<HttpException> { api.moveTask("${list}a", "${list}b") }.statusCode)
    }

    @Test
    fun `a task that the list already has is told with its status`() = runTest {
        val api = api(DavSamples.UID_TAKEN, status = HttpStatusCode.Conflict)

        assertEquals(409, assertFailsWith<HttpException> { api.saveTask("${list}b.ics", "x", null) }.statusCode)
    }

    @Test
    fun `the lists of somebody with a space or an apostrophe in their name are their own`() = runTest {
        for ((folder, user) in listOf("ana%20maria" to "ana maria", "o%27brien" to "o'brien")) {
            val home = "/dav/calendars/$folder/"

            val own = api(aList(path = "${home}a/", owner = user)).getLists(home).single()
            val shared = api(aList(path = "${home}b/", owner = "ana")).getLists(home).single()

            assertEquals(null to "ana", own.ownerName to shared.ownerName)
        }
    }
}
