package com.desarrollodroide.nextcloudapps.network.ktor.api.tasks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskChanges
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskRef
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListTokenRefusedException
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import com.desarrollodroide.nextcloudapps.network.dav.DavFormatException
import com.desarrollodroide.nextcloudapps.network.dav.DavMultistatus
import com.desarrollodroide.nextcloudapps.network.dav.DavName
import com.desarrollodroide.nextcloudapps.network.dav.DavNames
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import com.desarrollodroide.nextcloudapps.network.dav.DavResponse
import com.desarrollodroide.nextcloudapps.network.dav.parseMultistatus
import com.desarrollodroide.nextcloudapps.network.dav.refused
import com.desarrollodroide.nextcloudapps.network.dav.withoutHost
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.decodeURLPart
import io.ktor.http.isSuccess
import io.ktor.http.withCharset
import io.ktor.utils.io.charsets.Charsets

internal class KtorTasksApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo
) : TasksApi {

    private val dav = DavRequests(httpClient, sessionProvider, Logger.withTag("KtorTasksApi"))

    override suspend fun findHome(): String {
        val principal = askFor("${dav.root}/remote.php/dav/", "<d:current-user-principal/>").pathIn(DavNames.PRINCIPAL)
        return askFor(principal, "<c:calendar-home-set/>").pathIn(DavNames.CALENDAR_HOME)
    }

    override suspend fun getLists(home: String): List<RemoteTaskList> {
        val answer = askFor(home, LIST_PROPERTIES, depth = "1")
        return answer.responses.filter { it.isTaskList() }.map { it.toList(home) }
    }

    override suspend fun getChanges(listPath: String, token: String): RemoteTaskChanges {
        val body = "<d:sync-collection $NAMESPACES><d:sync-token>${token.escaped()}</d:sync-token>" +
            "<d:sync-level>1</d:sync-level><d:prop><d:getetag/><d:getcontenttype/></d:prop></d:sync-collection>"
        val response = dav.sendXml("REPORT", listPath, body)
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            if ("valid-sync-token" in text) throw TaskListTokenRefusedException()
            throw response.refused("read the changes")
        }
        val answer = parseMultistatus(text)
        // The list itself is there when the answer was cut, and it is not a task.
        val (cut, tasks) = answer.responses.partition { it.status == INSUFFICIENT_STORAGE }
        return RemoteTaskChanges(
            changed = tasks.filter { it.status != NOT_FOUND && it.isTask() }.mapNotNull { it.toRef() },
            gone = tasks.filter { it.status == NOT_FOUND }.map { it.path },
            token = answer.syncToken ?: throw DavFormatException("The changes came without a token"),
            complete = cut.isEmpty()
        )
    }

    override suspend fun getAllRefs(listPath: String): List<RemoteTaskRef> {
        val body = "<c:calendar-query $NAMESPACES><d:prop><d:getetag/></d:prop><c:filter>" +
            "<c:comp-filter name=\"VCALENDAR\"><c:comp-filter name=\"VTODO\"/></c:comp-filter>" +
            "</c:filter></c:calendar-query>"
        return dav.ask(READ, "REPORT", listPath, body, depth = "1").responses.mapNotNull { it.toRef() }
    }

    override suspend fun getTasks(listPath: String, paths: List<String>): List<RemoteTask> {
        if (paths.isEmpty()) return emptyList()
        val body = "<c:calendar-multiget $NAMESPACES><d:prop><d:getetag/><c:calendar-data/></d:prop>" +
            paths.joinToString("") { "<d:href>${it.escaped()}</d:href>" } + "</c:calendar-multiget>"
        return dav.ask(READ, "REPORT", listPath, body, depth = "1").responses.mapNotNull { response ->
            val etag = response.text(DavNames.ETAG) ?: return@mapNotNull null
            val ics = response.text(DavNames.CALENDAR_DATA) ?: return@mapNotNull null
            RemoteTask(response.path, etag, ics)
        }
    }

    override suspend fun saveTask(path: String, ics: String, etag: String?): String? {
        val response = dav.send("PUT", path) {
            if (etag == null) header(HttpHeaders.IfNoneMatch, "*") else header(HttpHeaders.IfMatch, etag)
            setBody(TextContent(ics, ContentType("text", "calendar").withCharset(Charsets.UTF_8)))
        }
        response.throwUnlessDone("save the task")
        return (response.headers["OC-ETag"] ?: response.headers[HttpHeaders.ETag])?.asStored()
    }

    override suspend fun deleteTask(path: String, etag: String?) {
        dav.send("DELETE", path) { etag?.let { header(HttpHeaders.IfMatch, it) } }.throwUnlessDone("delete the task")
    }

    override suspend fun moveTask(path: String, to: String) {
        dav.send("MOVE", path) {
            header("Destination", dav.address(to))
            header("Overwrite", "F")
        }.throwUnlessDone("move the task")
    }

    override suspend fun createList(home: String, list: NewTaskList): String {
        val path = "${home.trimEnd('/')}/${list.id}/"
        val look = "<d:displayname>${list.name.escaped()}</d:displayname>" +
            "<a:calendar-color>${list.color.escaped()}</a:calendar-color>"
        val body = "<d:mkcol $NAMESPACES><d:set><d:prop><d:resourcetype><d:collection/><c:calendar/></d:resourcetype>" +
            look + "<c:supported-calendar-component-set><c:comp name=\"VTODO\"/></c:supported-calendar-component-set>" +
            "</d:prop></d:set></d:mkcol>"
        val response = dav.sendXml("MKCOL", path, body)
        if (response.status == HttpStatusCode.MethodNotAllowed) {
            // It is there already, from a request whose answer was lost. It may have been called something else then.
            val change = "<d:propertyupdate $NAMESPACES><d:set><d:prop>$look</d:prop></d:set></d:propertyupdate>"
            val changed = dav.sendXml("PROPPATCH", path, change)
            if (!changed.status.isSuccess()) throw changed.refused("create the list")
        } else {
            response.throwUnlessDone("create the list")
        }
        return path
    }

    /**
     * What is changed is answered with a 201 or a 204. Any other good answer is of somebody in between, as the page of
     * a public wifi, and nothing has got to the server. As a 503 it waits.
     */
    private fun HttpResponse.throwUnlessDone(what: String) {
        if (status == HttpStatusCode.Created || status == HttpStatusCode.NoContent) return
        if (!status.isSuccess()) throw refused(what)
        throw HttpException(HttpStatusCode.ServiceUnavailable.value, "Failed to $what: $status")
    }

    // ==================== Reading the answers ====================

    private fun DavResponse.isTaskList(): Boolean {
        val type = property(DavNames.RESOURCE_TYPE)?.children.orEmpty()
        val holds = property(DavNames.COMPONENTS)?.children.orEmpty().mapNotNull { it.attribute("name") }
        return type.any { it.matches(CALENDAR) } &&
            type.none { it.matches(SUBSCRIBED) || it.matches(DELETED) } &&
            "VTODO" in holds &&
            !path.trimEnd('/').substringAfterLast('/').startsWith(DECK_PREFIX)
    }

    private fun DavResponse.toList(home: String): RemoteTaskList {
        val privileges = property(DavNames.PRIVILEGES)?.children.orEmpty().flatMap { it.children }.map { it.name }
        // The path comes encoded, and the owner does not: "ana%20maria" is "ana maria".
        val me = home.trimEnd('/').substringAfterLast('/').decodeURLPart()
        val owner = property(DavNames.OWNER)?.child(DavNames.HREF)?.text?.trimEnd('/')?.substringAfterLast('/')
        val ownerName = (text(DavNames.OWNER_NAME) ?: owner).takeIf { owner != null && owner != me }
        val name = text(DavNames.DISPLAY_NAME) ?: path.trimEnd('/').substringAfterLast('/')
        return RemoteTaskList(
            path = path,
            // The server adds the owner to the name of what somebody shares, and it is told apart.
            name = if (ownerName == null) name else name.removeSuffix(" ($ownerName)"),
            // Some apps write it with an alpha at the end.
            color = text(DavNames.COLOR)?.takeIf { COLOR.matches(it) }?.take(COLOR_LENGTH),
            order = text(DavNames.ORDER)?.toIntOrNull() ?: 0,
            canWrite = privileges.any { it == "write" || it == "write-content" || it == "all" },
            ownerName = ownerName,
            token = text(DavNames.SYNC_TOKEN)
        )
    }

    /** A list may be a calendar with events too. Without a content type it is not known, so it is asked for. */
    private fun DavResponse.isTask(): Boolean {
        val type = text(DavNames.CONTENT_TYPE)?.lowercase() ?: return true
        return "component=" !in type || "component=vtodo" in type
    }

    private fun DavResponse.toRef(): RemoteTaskRef? = text(DavNames.ETAG)?.let { RemoteTaskRef(path, it) }

    private fun DavMultistatus.pathIn(property: DavName): String =
        responses.firstNotNullOfOrNull { it.property(property)?.child(DavNames.HREF)?.text }?.withoutHost()
            ?: throw DavFormatException("The server does not say its ${property.local}")

    private suspend fun askFor(path: String, properties: String, depth: String = "0"): DavMultistatus =
        dav.ask(READ, "PROPFIND", path, "<d:propfind $NAMESPACES><d:prop>$properties</d:prop></d:propfind>", depth)

    /** Apache marks the ones of what it compresses, and the server does not know them with the mark. */
    private fun String.asStored(): String? =
        removePrefix("W/").replace("-gzip\"", "\"").takeIf { it.length > 2 && it.startsWith('"') }

    private fun String.escaped(): String =
        replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private companion object {
        const val READ = "read the tasks"
        const val NOT_FOUND = 404
        const val INSUFFICIENT_STORAGE = 507
        const val COLOR_LENGTH = 7

        /** The lists that stand for the boards of Deck: read only, and Deck is already one of the apps. */
        const val DECK_PREFIX = "app-generated--deck--"

        const val NAMESPACES = "xmlns:d=\"${DavNames.DAV}\" xmlns:c=\"${DavNames.CALDAV}\" " +
            "xmlns:a=\"${DavNames.APPLE}\" xmlns:nc=\"${DavNames.NEXTCLOUD}\""
        const val LIST_PROPERTIES = "<d:resourcetype/><d:displayname/><d:owner/><d:sync-token/>" +
            "<d:current-user-privilege-set/><c:supported-calendar-component-set/><a:calendar-color/>" +
            "<a:calendar-order/><nc:owner-displayname/>"

        val COLOR = Regex("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?")
        val CALENDAR = DavName(DavNames.CALDAV, "calendar")
        val SUBSCRIBED = DavName("http://calendarserver.org/ns/", "subscribed")
        val DELETED = DavName(DavNames.NEXTCLOUD, "deleted-calendar")
    }
}
