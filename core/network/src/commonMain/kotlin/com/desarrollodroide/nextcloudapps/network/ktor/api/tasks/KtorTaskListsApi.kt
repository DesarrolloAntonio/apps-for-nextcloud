package com.desarrollodroide.nextcloudapps.network.ktor.api.tasks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrash
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListsApi
import com.desarrollodroide.nextcloudapps.network.dav.DavName
import com.desarrollodroide.nextcloudapps.network.dav.DavNames
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import com.desarrollodroide.nextcloudapps.network.dav.DavResponse
import com.desarrollodroide.nextcloudapps.network.dav.escapedForXml
import com.desarrollodroide.nextcloudapps.network.dav.parseMultistatus
import com.desarrollodroide.nextcloudapps.network.dav.refused
import com.desarrollodroide.nextcloudapps.network.dav.throwUnlessDone
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class KtorTaskListsApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo
) : TaskListsApi {

    private val dav = DavRequests(httpClient, sessionProvider, Logger.withTag("KtorTaskListsApi"))

    override suspend fun createList(home: String, list: NewTaskList): String {
        val path = "${home.trimEnd('/')}/${list.id}/"
        val look = lookOf(list.name, list.color)
        val body = "<d:mkcol ${DavNames.DECLARED}><d:set><d:prop>" +
            "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype>" + look + "<c:supported-calendar-component-set><c:comp name=\"VTODO\"/></c:supported-calendar-component-set>" +
            "</d:prop></d:set></d:mkcol>"
        val response = dav.sendXml("MKCOL", path, body)
        if (response.status == HttpStatusCode.MethodNotAllowed) {
            // It is there already, from a request whose answer was lost. It may have been called something else then.
            change(path, look, "create the list")
        } else {
            response.throwUnlessDone("create the list")
        }
        return path
    }

    override suspend fun editList(path: String, name: String, color: String) =
        change(path, lookOf(name, color), "change the list")

    override suspend fun orderList(path: String, order: Int) =
        change(path, "<a:calendar-order>$order</a:calendar-order>", "order the lists")

    private fun lookOf(name: String, color: String) = "<d:displayname>${name.escapedForXml()}</d:displayname>" +
        "<a:calendar-color>${color.escapedForXml()}</a:calendar-color>"

    /** The answer is good even if the server has refused one of the [properties], and then it says so inside. */
    private suspend fun change(path: String, properties: String, what: String) {
        val set = "<d:set><d:prop>$properties</d:prop></d:set>"
        val body = "<d:propertyupdate ${DavNames.DECLARED}>$set</d:propertyupdate>"
        val response = dav.sendXml("PROPPATCH", path, body)
        if (!response.status.isSuccess()) throw response.refused(what)
        val answer = parseMultistatus(response.bodyAsText())
        if (answer.responses.none { it.properties.isNotEmpty() }) {
            throw HttpException(HttpStatusCode.Forbidden.value, "Failed to $what: the server did not take it")
        }
    }

    override suspend fun deleteList(path: String) = dav.send("DELETE", path).throwUnlessDone("delete the list")

    // ==================== Sharing ====================

    override suspend fun getSharees(path: String): List<ListSharee> {
        val body = "<d:propfind ${DavNames.DECLARED}><d:prop><o:invite/></d:prop></d:propfind>"
        val list = dav.ask("read who sees the list", "PROPFIND", path, body, depth = "0").responses.firstOrNull()
        return list?.property(INVITE)?.childrenNamed(USER).orEmpty().mapNotNull { user ->
            val id = user.child(DavNames.HREF)?.text?.decodeURLPart() ?: return@mapNotNull null
            ListSharee(
                id = id,
                name = user.child(COMMON_NAME)?.text?.ifEmpty { null } ?: id.substringAfterLast('/'),
                kind = when {
                    "/groups/" in id -> ListSharee.Kind.GROUP
                    "/circles/" in id -> ListSharee.Kind.TEAM
                    else -> ListSharee.Kind.PERSON
                },
                canWrite = user.child(ACCESS)?.child(READ_WRITE) != null
            )
        }
    }

    override suspend fun findPeople(home: String, query: String): List<ListSharee> {
        val me = "principal:principals/users/" + home.trimEnd('/').substringAfterLast('/').decodeURLPart()
        return (findPrincipals(query) + findTeams(query)).filter { it.id != me }.distinctBy { it.id }
    }

    private suspend fun findPrincipals(query: String): List<ListSharee> {
        val body = "<d:principal-property-search ${DavNames.DECLARED}><d:property-search>" +
            "<d:prop><d:displayname/></d:prop><d:match>${query.escapedForXml()}</d:match></d:property-search>" +
            "<d:prop><d:displayname/><c:calendar-user-type/></d:prop><d:apply-to-principal-collection-set/>" +
            "</d:principal-property-search>"
        val root = "${dav.root}/remote.php/dav/"
        return dav.ask("look for people", "REPORT", root, body, depth = "0").responses.mapNotNull { found ->
            val kind = when (found.text(USER_TYPE)) {
                "INDIVIDUAL" -> ListSharee.Kind.PERSON
                "GROUP" -> ListSharee.Kind.GROUP
                // The rooms and the things that are booked are among them too.
                else -> return@mapNotNull null
            }
            val principal = found.path.removePrefix(root).trimEnd('/').decodeURLPart()
            val name = found.text(DavNames.DISPLAY_NAME) ?: principal.substringAfterLast('/')
            ListSharee(id = "principal:$principal", name = name, kind = kind)
        }
    }

    /** The teams are not among the principals that can be looked for. A server without them has none to tell. */
    private suspend fun findTeams(query: String): List<ListSharee> {
        val path = "${dav.root}/ocs/v2.php/apps/files_sharing/api/v1/sharees?format=json&itemType=principals" +
            "&perPage=$AT_MOST&search=${query.encodeURLParameter()}"
        val response = dav.send("GET", path) { header("OCS-APIRequest", "true") }
        if (!response.status.isSuccess()) return emptyList()
        return try {
            val answer = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            val data = answer["ocs"]?.jsonObject?.get("data")?.jsonObject
            val found = listOf(data?.get("circles"), data?.get("exact")?.jsonObject?.get("circles"))
            found.flatMap { it?.jsonArray.orEmpty() }.map { it.jsonObject }.map { team ->
                val id = team.getValue("value").jsonObject.getValue("shareWith").jsonPrimitive.content
                val name = team.getValue("label").jsonPrimitive.content
                ListSharee(id = "principal:principals/circles/$id", name = name, kind = ListSharee.Kind.TEAM)
            }
        } catch (e: IllegalArgumentException) {
            emptyList()
        } catch (e: NoSuchElementException) {
            emptyList()
        }
    }

    override suspend fun share(path: String, sharee: ListSharee) {
        val access = if (sharee.canWrite) "<o:read-write/>" else ""
        changeSharing(path, "<o:set><d:href>${sharee.id.escapedForXml()}</d:href>$access</o:set>", "share the list")
    }

    override suspend fun stopSharing(path: String, shareeId: String) =
        changeSharing(path, "<o:remove><d:href>${shareeId.escapedForXml()}</d:href></o:remove>", "stop sharing the list")

    private suspend fun changeSharing(path: String, change: String, what: String) {
        val response = dav.sendXml("POST", path, "<o:share ${DavNames.DECLARED}>$change</o:share>")
        if (!response.status.isSuccess()) throw response.refused(what)
    }

    // ==================== Trash bin ====================

    override suspend fun getTrash(home: String): RemoteTrash {
        val look = "<d:propfind ${DavNames.DECLARED}><d:prop><d:resourcetype/><d:displayname/><a:calendar-color/>" +
            "<c:supported-calendar-component-set/><nc:deleted-at/><nc:trash-bin-retention-duration/>" +
            "</d:prop></d:propfind>"
        val there = dav.ask(READ_TRASH, "PROPFIND", home, look, depth = "1").responses
        val bin = there.firstOrNull { it.isA(TRASH_BIN) }
        val keptSeconds = bin?.text(KEPT_FOR)?.toLongOrNull()
        // With zero days nothing gets to be in it.
        if (bin == null || keptSeconds == 0L) return RemoteTrash(emptyList(), emptyList(), keptSeconds, isThere = false)
        return RemoteTrash(
            lists = there.filter { it.isA(DavNames.DELETED_CALENDAR) && it.holdsTasks() }.map { list ->
                RemoteTrashedList(
                    path = list.path,
                    name = list.text(DavNames.DISPLAY_NAME) ?: list.path.trimEnd('/').substringAfterLast('/'),
                    color = list.text(DavNames.COLOR),
                    deletedAt = list.text(DELETED_AT)
                )
            },
            tasks = getTrashedTasks(bin.path),
            keptSeconds = keptSeconds,
            isThere = true
        )
    }

    private suspend fun getTrashedTasks(bin: String): List<RemoteTrashedTask> {
        val body = "<c:calendar-query ${DavNames.DECLARED}><d:prop><nc:deleted-at/><nc:calendar-uri/>" +
            "<nc:source-calendar-uri/><c:calendar-data/></d:prop><c:filter><c:comp-filter name=\"VCALENDAR\">" +
            "<c:comp-filter name=\"VTODO\"/></c:comp-filter></c:filter></c:calendar-query>"
        val path = "${bin.trimEnd('/')}/objects"
        return dav.ask(READ_TRASH, "REPORT", path, body, depth = "1").responses.mapNotNull { task ->
            val ics = task.text(DavNames.CALENDAR_DATA) ?: return@mapNotNull null
            RemoteTrashedTask(task.path, ics, task.text(LIST_URI), task.text(DELETED_AT))
        }
    }

    private fun DavResponse.isA(type: DavName) = property(DavNames.RESOURCE_TYPE)?.child(type) != null

    private fun DavResponse.holdsTasks() =
        property(DavNames.COMPONENTS)?.children.orEmpty().any { it.attribute("name") == "VTODO" }

    override suspend fun restore(home: String, path: String) {
        // Where it goes is known by the server: this is only the name of the way back.
        val to = "${home.trimEnd('/')}/trashbin/restore/file"
        dav.send("MOVE", path) { header("Destination", dav.address(to)) }.throwUnlessDone("restore it")
    }

    override suspend fun deleteForGood(path: String) =
        dav.send("DELETE", path) { header("X-NC-CalDAV-No-Trashbin", "1") }.throwUnlessDone("delete it for good")

    // ==================== For other apps ====================

    override suspend fun export(path: String): String {
        val response = dav.send("GET", "${path.trimEnd('/')}/?export")
        if (!response.status.isSuccess()) throw response.refused("export the list")
        return response.bodyAsText()
    }

    override fun addressOf(path: String): String = dav.address(path)

    override suspend fun getCalendarAddress(day: String): String? {
        val path = "${dav.root}/ocs/v2.php/core/navigation/apps?format=json"
        val response = dav.send("GET", path) { header("OCS-APIRequest", "true") }
        if (!response.status.isSuccess()) throw response.refused("read the apps")
        val answer = Json.parseToJsonElement(response.bodyAsText()).jsonObject.getValue("ocs").jsonObject
        val names = answer.getValue("data").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        return dav.address("${dav.root}/index.php/apps/calendar/dayGridMonth/$day").takeIf { "calendar" in names }
    }

    private companion object {
        const val READ_TRASH = "read the trash bin"
        const val AT_MOST = 50

        val INVITE = DavName(DavNames.OWNCLOUD, "invite")
        val USER = DavName(DavNames.OWNCLOUD, "user")
        val COMMON_NAME = DavName(DavNames.OWNCLOUD, "common-name")
        val ACCESS = DavName(DavNames.OWNCLOUD, "access")
        val READ_WRITE = DavName(DavNames.OWNCLOUD, "read-write")
        val USER_TYPE = DavName(DavNames.CALDAV, "calendar-user-type")
        val TRASH_BIN = DavName(DavNames.NEXTCLOUD, "trash-bin")
        val KEPT_FOR = DavName(DavNames.NEXTCLOUD, "trash-bin-retention-duration")
        val DELETED_AT = DavName(DavNames.NEXTCLOUD, "deleted-at")
        val LIST_URI = DavName(DavNames.NEXTCLOUD, "calendar-uri")
    }
}
