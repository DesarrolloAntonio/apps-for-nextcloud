package com.desarrollodroide.nextcloudapps.e2e.tasks

import android.util.Base64
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListsApi
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.koin.core.context.GlobalContext
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * What the tests of Tasks work with. It is made and looked at **without the app**, as another device of the user would,
 * and it only touches the lists whose address starts with [PREFIX]: the rest of the account is not of the tests.
 */
object TasksFixture {

    const val PREFIX = "qa-tasks-"

    private val koin get() = GlobalContext.get()
    private val repository: TasksRepository get() = koin.get()
    private val sync: TasksSyncManagerContract get() = koin.get()
    val api: TasksApi get() = koin.get()
    val listsApi: TaskListsApi get() = koin.get()

    // ==================== What the app has ====================

    private fun <T> withAccount(block: suspend (NextcloudAccount) -> T): T = runBlocking {
        block(checkNotNull(koin.get<AuthRepository>().getCurrentSession()) { "There is no session open" })
    }

    fun sync() = withAccount { sync.sync(it).getOrThrow() }

    fun forgetEverythingHere() = runBlocking { sync.forget() }

    fun forgetPreferences() = koin.get<TasksPreferencesRepository>().run {
        defaultListId = null
        views = emptyMap()
    }

    fun pending(): Int = withAccount { sync.observePendingSyncCount(it).first() }

    fun list(name: String): TaskList? =
        withAccount { account -> repository.observeLists(account).first().firstOrNull { it.name == name } }

    fun task(title: String): Task? =
        withAccount { account -> repository.observeTasks(account).first().firstOrNull { it.title == title } }

    fun move(title: String, toList: String) = runBlocking {
        repository.moveTask(checkNotNull(task(title)).id, checkNotNull(list(toList)).id).getOrThrow()
    }

    // ==================== What the server has ====================

    /** Whose server it is for what is asked to it without the app. */
    private var account = E2ETestConfig.accountA

    /** What [block] asks to the server is asked by [other]. */
    fun <T> by(other: E2ETestConfig.Account, block: () -> T): T {
        val before = account
        account = other
        return try { block() } finally { account = before }
    }

    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()

    /** The text of the answer, or null if it does not go well. */
    private fun ask(method: String, path: String, body: String? = null, vararg headers: Pair<String, String>): String? {
        val basic = Base64.encodeToString("${account.username}:${account.appPassword}".toByteArray(), Base64.NO_WRAP)
        val type = if (method == "PUT") "text/calendar; charset=utf-8" else "application/xml; charset=utf-8"
        val request = Request.Builder().url(E2ETestConfig.serverUrl.trimEnd('/') + path)
            .header("Authorization", "Basic $basic")
            .header("OCS-APIRequest", "true")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .method(method, body?.toRequestBody(type.toMediaType()))
            .build()
        // A connection each time: the ones from before the network was taken away look alive, and nobody answers.
        val pool = ConnectionPool()
        return try {
            client.newBuilder().connectionPool(pool).build().newCall(request).execute().use { response ->
                response.body!!.string().takeIf { response.isSuccessful }
            }
        } finally {
            pool.evictAll()
        }
    }

    private fun must(method: String, path: String, body: String? = null, vararg headers: Pair<String, String>): String =
        checkNotNull(ask(method, path, body, *headers)) { "The server did not take $method $path" }

    private val userIds = mutableMapOf<E2ETestConfig.Account, String>()

    private val userId: String
        get() = userIds.getOrPut(account) {
            checkNotNull(Regex("<id>([^<]+)</id>").find(must("GET", "/ocs/v2.php/cloud/user"))).groupValues[1]
        }

    private val home: String get() = "/remote.php/dav/calendars/$userId/"

    /** The ones that the test that is running has. */
    private val taken = mutableSetOf<String>()

    fun startTest() = taken.clear()

    /**
     * An empty list. It is one that another test has left, if there is any: the server only lets a few be made each
     * hour.
     *
     * @return the path of the list.
     */
    fun createList(name: String): String {
        val path = lists().keys.firstOrNull { it !in taken }?.also { rename(it, name) } ?: makeList(name)
        taken += path
        return path
    }

    private fun rename(list: String, name: String) {
        files(list).keys.forEach { must("DELETE", it) }
        must(
            "PROPPATCH", list,
            """<d:propertyupdate xmlns:d="DAV:"><d:set><d:prop><d:displayname>$name</d:displayname></d:prop></d:set>
                </d:propertyupdate>"""
        )
    }

    private fun makeList(name: String): String {
        val path = "$home$PREFIX${UUID.randomUUID()}/"
        must(
            "MKCOL", path,
            """<d:mkcol xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:set><d:prop>
                <d:resourcetype><d:collection/><c:calendar/></d:resourcetype><d:displayname>$name</d:displayname>
                <c:supported-calendar-component-set><c:comp name="VTODO"/></c:supported-calendar-component-set>
                </d:prop></d:set></d:mkcol>"""
        )
        return path
    }

    /** @param more other lines of the task, as they go in its file. */
    fun addElsewhere(list: String, title: String, vararg more: String) {
        val uid = UUID.randomUUID().toString()
        val lines = listOf(
            "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//QA//Another device//EN", "BEGIN:VTODO", "UID:$uid",
            "DTSTAMP:20260101T080000Z", "CREATED:20260101T080000Z", "LAST-MODIFIED:20260101T080000Z",
            "SUMMARY:$title", *more, "END:VTODO", "END:VCALENDAR", ""
        )
        must("PUT", "$list$uid.ics", lines.joinToString("\r\n"), "If-None-Match" to "*")
    }

    /** [list] of [account] is seen by [other] too, only to read it. */
    fun shareElsewhere(list: String, other: E2ETestConfig.Account) {
        val who = "principal:principals/users/" + by(other) { userId }
        must(
            "POST", list,
            """<o:share xmlns:d="DAV:" xmlns:o="http://owncloud.org/ns">
                <o:set><d:href>$who</d:href></o:set></o:share>"""
        )
    }

    /** The titles of what is in the bin of the server, whatever list they were in. */
    fun deletedTasks(): List<String> = files("${home}trashbin/objects/").values.map { it.title }

    /** The names of the lists, in the order that the server keeps. */
    fun listsInOrder(): List<String> {
        val body = """<d:propfind xmlns:d="DAV:" xmlns:a="http://apple.com/ns/ical/"><d:prop><d:displayname/>
            <d:resourcetype/><a:calendar-order/></d:prop></d:propfind>"""
        return responses(must("PROPFIND", home, body, "Depth" to "1"))
            .filter { "deleted-calendar" !in it && path(it).trimEnd('/').substringAfterLast('/').startsWith(PREFIX) }
            .sortedBy { Regex("calendar-order>(\\d+)<").find(it)?.groupValues?.get(1)?.toInt() ?: 0 }
            .map { Regex("<d:displayname>([^<]*)</d:displayname>").find(it)!!.groupValues[1] }
    }

    /** The file the server has of the task. Null if it does not have it. */
    fun fileOf(list: String, title: String): String? = files(list).values.singleOrNull { it.title == title }

    fun renameElsewhere(list: String, title: String, newTitle: String) {
        val (path, ics) = files(list).entries.single { it.value.title == title }
        must("PUT", path, ics.replace("SUMMARY:$title", "SUMMARY:$newTitle"))
    }

    fun deleteElsewhere(list: String, title: String) {
        must("DELETE", files(list).entries.single { it.value.title == title }.key)
    }

    /** Whether each task is done, by its title. Two with the same title are told as one of `title (2)`. */
    fun onServer(list: String): Map<String, Boolean> {
        val seen = mutableMapOf<String, Int>()
        return files(list).values.associate { ics ->
            val times = (seen[ics.title] ?: 0) + 1
            seen[ics.title] = times
            (if (times == 1) ics.title else "${ics.title} ($times)") to ("STATUS:COMPLETED" in ics)
        }
    }

    private val String.title: String
        get() = lineSequence().first { it.startsWith("SUMMARY") }.substringAfter(':').trim()

    /** The files of the list by their paths. */
    private fun files(list: String): Map<String, String> {
        val answer = must(
            "REPORT", list,
            """<c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                <d:prop><c:calendar-data/></d:prop><c:filter><c:comp-filter name="VCALENDAR">
                <c:comp-filter name="VTODO"/></c:comp-filter></c:filter>
                </c:calendar-query>""",
            "Depth" to "1"
        )
        return responses(answer).mapNotNull { response ->
            val ics = Regex("<[a-z]+:calendar-data[^>]*>(.*?)</[a-z]+:calendar-data>", RegexOption.DOT_MATCHES_ALL)
                .find(response)?.groupValues?.get(1) ?: return@mapNotNull null
            path(response) to ics.replace("&#13;", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        }.toMap()
    }

    private fun responses(answer: String): List<String> =
        Regex("<d:response>(.*?)</d:response>", RegexOption.DOT_MATCHES_ALL).findAll(answer)
            .map { it.groupValues[1] }.toList()

    private fun path(response: String): String =
        checkNotNull(Regex("<d:href>([^<]+)</d:href>").find(response)).groupValues[1]

    /** The names of the lists of the tests that there are. */
    fun lists(): Map<String, String> {
        val body = """<d:propfind xmlns:d="DAV:"><d:prop><d:displayname/><d:resourcetype/></d:prop></d:propfind>"""
        // The deleted ones are still told, with another type.
        val there = responses(must("PROPFIND", home, body, "Depth" to "1")).filter { "deleted-calendar" !in it }
        return there.associate { response ->
            val name = Regex("<d:displayname>([^<]*)</d:displayname>").find(response)?.groupValues?.get(1)
            path(response) to name.orEmpty()
        }.filterKeys { it.trimEnd('/').substringAfterLast('/').startsWith(PREFIX) }
    }

    /** Deletes every list of the tests, and does not leave them in the trash bin of the calendars. */
    fun clean() {
        lists().keys.forEach { ask("DELETE", it, null, "X-NC-CalDAV-No-Trashbin" to "1") }
    }
}
