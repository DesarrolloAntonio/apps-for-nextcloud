package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TaskVersion
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskChanges
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskRef
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrash
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedList
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListTokenRefusedException
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListsApi
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal fun taskFile(uid: String, title: String, extra: String = "") =
    "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VTODO\r\nUID:$uid\r\nSUMMARY:$title\r\n" +
        "${extra}END:VTODO\r\nEND:VCALENDAR\r\n"

/**
 * A server that keeps the rules of the real one: the token of a list is the number of its last change, and of what
 * happened to a path since a token it only tells the worst.
 */
internal class FakeTasksServer : TasksApi, TaskListsApi {
    private enum class Change { ADDED, MODIFIED, DELETED }
    private class Entry(val path: String, val change: Change, val number: Int)
    private class Calendar(var info: RemoteTaskList) {
        val files = linkedMapOf<String, Pair<String, String>>()
        var log = mutableListOf<Entry>()
        var number = 1
    }

    var home = "/dav/calendars/ana/"
    private val calendars = linkedMapOf<String, Calendar>()
    private var versions = 0

    /** What was asked for, in order: `lists`, `changes home`, `refs home`, `tasks home 2`. */
    val requests = mutableListOf<String>()
    var before: suspend (request: String) -> Unit = {}
    /** The answer about the changes is cut after so many. */
    var changesAtOnce = Int.MAX_VALUE
    /** It says that there are more changes, and always from the same one. */
    var isStuck = false

    fun path(list: String, file: String? = null) = "$home$list/" + file?.let { "$it.ics" }.orEmpty()

    fun addList(name: String, canWrite: Boolean = true, ownerName: String? = null) {
        calendars[path(name)] =
            Calendar(RemoteTaskList(path(name), name, null, calendars.size, canWrite, ownerName, null))
    }

    fun removeList(name: String) { calendars.remove(path(name)) }

    fun put(list: String, file: String, ics: String = taskFile(file, file)) {
        val calendar = calendars.getValue(path(list))
        val isNew = path(list, file) !in calendar.files
        calendar.files[path(list, file)] = "\"${++versions}\"" to ics
        calendar.note(path(list, file), if (isNew) Change.ADDED else Change.MODIFIED)
    }

    fun delete(list: String, file: String) {
        val calendar = calendars.getValue(path(list))
        calendar.files.remove(path(list, file))
        calendar.note(path(list, file), Change.DELETED)
    }

    /** Somebody moves it from another device. */
    fun moveElsewhere(from: String, file: String, to: String) {
        val ics = files(from).getValue(file)
        delete(from, file)
        put(to, file, ics)
    }

    private fun Calendar.note(path: String, change: Change) { log += Entry(path, change, number++) }

    /** What the server does with the old changes after some weeks. */
    fun forgetChanges(list: String) { calendars.getValue(path(list)).log.clear() }

    /** The server goes back to a copy of itself. */
    fun restore(list: String, number: Int) {
        calendars.getValue(path(list)).let { it.number = number; it.log.clear() }
    }

    private suspend fun ask(request: String) { requests += request; before(request) }

    private fun nameOf(path: String) = path.removePrefix(home).trim('/')

    private fun calendar(path: String) = calendars[path] ?: throw HttpException(404, "No list")

    private fun token(number: Int) = "http://sabre.io/ns/sync/$number"

    override suspend fun findHome(): String { ask("home"); return home }

    override suspend fun getLists(home: String): List<RemoteTaskList> {
        ask("lists")
        if (home != this.home) throw HttpException(404, "No calendars")
        return calendars.values.map { it.info.copy(token = token(it.number)) }
    }

    override suspend fun getChanges(listPath: String, token: String): RemoteTaskChanges {
        ask("changes ${nameOf(listPath)}")
        val since = token.substringAfterLast('/').toIntOrNull() ?: throw TaskListTokenRefusedException()
        if (isStuck) return RemoteTaskChanges(emptyList(), emptyList(), token, complete = false)
        val calendar = calendar(listPath)
        val log = calendar.log.filter { it.number >= since }
        val part = log.take(changesAtOnce)
        val worst = part.groupBy { it.path }.mapValues { (_, all) -> all.maxOf { it.change } }
        return RemoteTaskChanges(
            changed = worst.filterValues { it != Change.DELETED }.keys
                .mapNotNull { path -> calendar.files[path]?.let { RemoteTaskRef(path, it.first) } },
            gone = worst.filterValues { it == Change.DELETED }.keys.toList(),
            token = token(if (part.size < log.size) part.last().number + 1 else calendar.number),
            complete = part.size == log.size
        )
    }

    override suspend fun getAllRefs(listPath: String): List<RemoteTaskRef> {
        ask("refs ${nameOf(listPath)}")
        return calendar(listPath).files.filterValues { "BEGIN:VEVENT" !in it.second }
            .map { (path, file) -> RemoteTaskRef(path, file.first) }
    }

    override suspend fun getTasks(listPath: String, paths: List<String>): List<RemoteTask> {
        ask("tasks ${nameOf(listPath)} ${paths.size}")
        val files = calendar(listPath).files
        return paths.mapNotNull { path -> files[path]?.let { RemoteTask(path, it.first, it.second) } }
    }

    private fun fileAt(path: String): Pair<String, String>? = calendars[path.listPath()]?.files?.get(path)

    private fun String.listPath() = substringBeforeLast('/') + "/"

    /** With the rules of Nextcloud: without permission to write, it says that the task does not exist. */
    private fun checkCanWrite(path: String) {
        val calendar = calendars[path.listPath()] ?: throw HttpException(409, "No list")
        if (!calendar.info.canWrite) throw HttpException(if (path in calendar.files) 404 else 403, "Read only")
    }

    override suspend fun saveTask(path: String, ics: String, etag: String?): String? {
        ask(if (etag == null) "add ${nameOf(path.listPath())}" else "save ${nameOf(path)}")
        checkCanWrite(path)
        val there = fileAt(path)
        if (etag == null && there != null) throw HttpException(412, "It exists")
        if (etag != null && there?.first != etag) throw HttpException(412, "Another version")
        refusesFile(ics)?.let { throw HttpException(it, "Not taken") }
        val uid = uidOf(ics)
        if (calendars.getValue(path.listPath()).files.any { it.key != path && uidOf(it.value.second) == uid }) {
            throw HttpException(uidTaken, "Calendar object with uid already exists in this calendar collection.")
        }
        val kept = retouch(ics)
        put(nameOf(path.listPath()), nameOf(path).substringAfter('/').removeSuffix(".ics"), kept)
        afterwards("save")
        return if (kept == ics) fileAt(path)?.first else null
    }

    override suspend fun deleteTask(path: String, etag: String?) {
        ask("delete ${nameOf(path)}")
        val there = fileAt(path) ?: throw HttpException(if (etag == null) 404 else 412, "It does not exist")
        checkCanWrite(path)
        if (etag != null && etag != there.first) throw HttpException(412, "Another version")
        delete(nameOf(path.listPath()), nameOf(path).substringAfter('/').removeSuffix(".ics"))
        afterwards("delete")
    }

    override suspend fun moveTask(path: String, to: String) {
        ask("move ${nameOf(path)} ${nameOf(to.listPath())}")
        if (fileAt(to) != null) throw HttpException(412, "It exists")
        val there = fileAt(path) ?: throw HttpException(404, "It does not exist")
        checkCanWrite(path)
        checkCanWrite(to)
        calendars.getValue(path.listPath()).let { it.files.remove(path); it.note(path, Change.DELETED) }
        calendars.getValue(to.listPath()).let { it.files[to] = there; it.note(to, Change.ADDED) }
        afterwards("move")
    }

    private fun uidOf(ics: String) = ics.substringAfter("UID:").substringBefore('\n').trim()

    /** With which status it says that another file of the list has the same task. It was a 400 before Nextcloud 32. */
    var uidTaken = 409
    /** With which status it refuses a file, if it does. */
    var refusesFile: (ics: String) -> Int? = { null }
    /** What it leaves saved of a file. */
    var retouch: (ics: String) -> String = { it }
    /** The change is made. What is thrown here is an answer that is lost. */
    var afterwards: suspend (verb: String) -> Unit = {}

    fun files(list: String): Map<String, String> = calendars.getValue(path(list)).files
        .map { (path, file) -> nameOf(path).substringAfter('/').removeSuffix(".ics") to file.second }.toMap()

    /** Of the tasks of the list. The name of a file that comes from this device is another one. */
    fun uids(list: String): List<String> = files(list).values.map(::uidOf).sorted()

    fun setCanWrite(list: String, canWrite: Boolean) {
        calendars.getValue(path(list)).let { it.info = it.info.copy(canWrite = canWrite) }
    }

    private val created = mutableMapOf<String, String>()

    /** Another one with the same id is the same one, as its path is. */
    override suspend fun createList(home: String, list: NewTaskList): String {
        ask("create ${list.name}")
        val path = created.getOrPut(list.id) { addList(list.name); path(list.name) }
        calendars.getValue(path).let { it.info = it.info.copy(name = list.name, color = list.color) }
        afterwards("create")
        return path
    }

    private val deletedLists = linkedMapOf<String, Calendar>()
    /** The path each one has in the bin, with the one it had and its file. */
    val deletedTasks = linkedMapOf<String, Pair<String, String>>()
    val sharees = mutableMapOf<String, List<ListSharee>>()
    val people = mutableListOf<ListSharee>()
    var hasTrash = true
    var hasCalendar = true

    fun infoOf(list: String) = calendars.getValue(path(list)).info

    override suspend fun editList(path: String, name: String, color: String) {
        ask("edit ${nameOf(path)}")
        calendar(path).let { it.info = it.info.copy(name = name, color = color) }
    }

    override suspend fun orderList(path: String, order: Int) {
        ask("order ${nameOf(path)} $order")
        calendar(path).let { it.info = it.info.copy(order = order) }
    }

    override suspend fun deleteList(path: String) {
        ask("delete list ${nameOf(path)}")
        deletedLists[path] = calendar(path)
        calendars.remove(path)
    }

    override suspend fun getSharees(path: String): List<ListSharee> {
        ask("sharees ${nameOf(path)}")
        return sharees[path].orEmpty()
    }

    override suspend fun findPeople(home: String, query: String): List<ListSharee> {
        ask("people $query")
        return people.filter { it.name.contains(query, ignoreCase = true) }
    }

    override suspend fun share(path: String, sharee: ListSharee) {
        ask("share ${nameOf(path)} ${sharee.id}")
        sharees[path] = sharees[path].orEmpty().filter { it.id != sharee.id } + sharee
    }

    override suspend fun stopSharing(path: String, shareeId: String) {
        ask("stop sharing ${nameOf(path)} $shareeId")
        sharees[path] = sharees[path].orEmpty().filter { it.id != shareeId }
    }

    /** Puts a file in the bin, as when it is deleted from [list]. */
    fun trash(list: String, file: String) {
        deletedTasks["${home}trashbin/objects/$file.ics"] = path(list, file) to files(list).getValue(file)
        delete(list, file)
    }

    override suspend fun getTrash(home: String): RemoteTrash {
        ask("trash")
        return RemoteTrash(
            lists = deletedLists.values.map { RemoteTrashedList(it.info.path, it.info.name, it.info.color, null) },
            tasks = deletedTasks.map { (path, was) ->
                RemoteTrashedTask(path, was.second, nameOf(was.first).substringBefore('/'), "2026-12-28T12:26:29+00:00")
            },
            keptSeconds = 2_592_000,
            isThere = hasTrash
        )
    }

    override suspend fun restore(home: String, path: String) {
        ask("restore ${nameOf(path)}")
        deletedLists.remove(path)?.let { calendars[path] = it }
        deletedTasks.remove(path)?.let { (was, ics) ->
            put(nameOf(was.listPath()), nameOf(was).substringAfter('/').removeSuffix(".ics"), ics)
        }
    }

    override suspend fun deleteForGood(path: String) {
        ask("delete for good ${nameOf(path)}")
        if (deletedLists.remove(path) == null && deletedTasks.remove(path) == null) throw HttpException(404, "No such")
    }

    override suspend fun export(path: String): String = calendar(path).files.values.joinToString("") { it.second }

    override fun addressOf(path: String): String = "https://c$path"

    override suspend fun getCalendarAddress(day: String): String? = "https://c/calendar/$day".takeIf { hasCalendar }
}

internal class FakeTasksDao : TasksDao {
    val accounts = mutableMapOf<String, String>()
    val lists = MutableStateFlow<List<TaskListEntity>>(emptyList())
    val tasks = MutableStateFlow<List<TaskEntity>>(emptyList())
    private var lastId = 0L

    /** Before each change of a task. What is thrown here is the app being closed right there. */
    var onWrite: () -> Unit = {}

    /** As a transaction of Room: if it does not get to the end, nothing of it stays. */
    private inline fun <T> atOnce(block: () -> T): T {
        val (tasksBefore, listsBefore) = tasks.value to lists.value
        try {
            return block()
        } catch (e: Throwable) {
            tasks.value = tasksBefore
            lists.value = listsBefore
            throw e
        }
    }

    override suspend fun change(id: Long, change: (TaskEntity) -> TaskEntity?) = atOnce { super.change(id, change) }

    override suspend fun changeSeveralIn(
        listIds: Set<Long>, change: (List<TaskEntity>) -> List<TaskEntity>
    ) = atOnce { super.changeSeveralIn(listIds, change) }

    override suspend fun insertFrom(listId: Long, copies: (List<TaskEntity>) -> List<TaskEntity>) =
        atOnce { super.insertFrom(listId, copies) }

    override suspend fun forgetList(listId: Long) = atOnce { super.forgetList(listId) }

    override suspend fun insertAndChange(task: TaskEntity, change: (List<TaskEntity>) -> List<TaskEntity>) =
        atOnce { super.insertAndChange(task, change) }

    override suspend fun insertCopyAndChange(
        id: Long, copy: (TaskEntity) -> TaskEntity, change: (TaskEntity) -> TaskEntity?
    ) = atOnce { super.insertCopyAndChange(id, copy, change) }

    override fun observeLists(accountId: String): Flow<List<TaskListEntity>> =
        lists.map { all -> all.filter { it.accountId == accountId }.sortedBy { it.sortOrder } }

    override fun observeTasks(accountId: String): Flow<List<TaskEntity>> =
        tasks.map { all ->
            all.filter { it.accountId == accountId && it.readable && it.syncStatus != TaskSyncStatus.PENDING_DELETE }
        }

    override fun observeTasksIn(accountId: String, statuses: List<TaskSyncStatus>): Flow<List<TaskEntity>> =
        tasks.map { all -> all.filter { it.accountId == accountId && it.syncStatus in statuses } }

    override fun observeCount(accountId: String, statuses: List<TaskSyncStatus>): Flow<Int> =
        observeTasksIn(accountId, statuses).map { it.size }

    override suspend fun getTask(id: Long) = tasks.value.firstOrNull { it.id == id }
    override suspend fun getTasksOfList(listId: Long) = tasks.value.filter { it.listId == listId }
    override suspend fun getList(id: Long) = lists.value.firstOrNull { it.id == id }
    override suspend fun getTasksIn(accountId: String, statuses: List<TaskSyncStatus>) =
        tasks.value.filter { it.accountId == accountId && it.syncStatus in statuses }.sortedBy { it.id }

    override suspend fun getTasksTouching(listId: Long) =
        tasks.value.filter { it.listId == listId || it.serverListId == listId }

    override suspend fun getTasksAt(accountId: String, paths: List<String>) =
        tasks.value.filter { it.accountId == accountId && (it.path in paths || it.sentPath in paths) }

    override suspend fun getMissing(accountId: String): List<TaskEntity> {
        val known = listOf(TaskSyncStatus.SYNCED, TaskSyncStatus.PENDING_DELETE)
        val lost = listOf(TaskSyncStatus.MISSING, TaskSyncStatus.GONE)
        return tasks.value.filter { it.accountId == accountId && it.syncStatus !in known }
            .filter { it.path == null || it.syncStatus in lost }.sortedBy { it.id }
    }

    override suspend fun getOther(accountId: String, uid: String, id: Long) = tasks.value
        .filter { it.accountId == accountId && it.uid == uid && it.id != id && it.path != null }
        .filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }
        .sortedWith(compareBy({ it.syncStatus != TaskSyncStatus.SYNCED }, { it.id })).firstOrNull()

    override suspend fun getHome(accountId: String): String? = accounts[accountId]
    override suspend fun saveAccount(account: TasksAccountEntity) { accounts[account.accountId] = account.home }
    override suspend fun getLists(accountId: String) = lists.value.filter { it.accountId == accountId }

    override suspend fun insertList(list: TaskListEntity): Long {
        check(lists.value.none { it.accountId == list.accountId && it.path == list.path }) { "UNIQUE task_lists.path" }
        lists.value += list.copy(id = ++lastId)
        return lastId
    }

    override suspend fun updateList(list: TaskListEntity) {
        lists.value = lists.value.map { if (it.id == list.id) list else it }
    }

    override suspend fun deleteList(listId: Long) { lists.value = lists.value.filter { it.id != listId } }

    override suspend fun getVersions(listId: Long): List<TaskVersion> = tasks.value.filter { it.serverListId == listId }
        .mapNotNull { task -> task.path?.let { TaskVersion(task.id, it, task.remoteEtag ?: task.etag) } }

    override suspend fun insertTask(task: TaskEntity): Long {
        onWrite()
        checkPath(task)
        tasks.value += task.copy(id = ++lastId)
        return lastId
    }

    /** As the index of the table: any number of tasks may have none. */
    private fun checkPath(task: TaskEntity) = check(
        task.path == null ||
            tasks.value.none { it.id != task.id && it.accountId == task.accountId && it.path == task.path }
    ) { "UNIQUE tasks.path" }

    override suspend fun updateTask(task: TaskEntity) {
        onWrite()
        checkPath(task)
        tasks.value = tasks.value.map { if (it.id == task.id) task else it }
    }

    override suspend fun deleteTasks(ids: List<Long>) { tasks.value = tasks.value.filter { it.id !in ids } }

    override suspend fun saveToken(listId: Long, token: String?) {
        lists.value = lists.value.map { if (it.id == listId) it.copy(token = token) else it }
    }

    override suspend fun saveFullCheck(listId: Long, token: String?, at: Long) {
        lists.value = lists.value.map { if (it.id == listId) it.copy(token = token, fullCheckAt = at) else it }
    }

    override suspend fun clearTasks() { tasks.value = emptyList() }
    override suspend fun clearLists() { lists.value = emptyList() }
    override suspend fun clearAccounts() { accounts.clear() }
}
