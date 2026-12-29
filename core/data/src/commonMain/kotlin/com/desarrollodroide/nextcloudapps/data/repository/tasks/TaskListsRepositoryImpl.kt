package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.fieldsOf
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.tasksAccountId
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDate
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash
import com.desarrollodroide.nextcloudapps.model.tasks.TrashedItem
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTrashedTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.TaskListsApi
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class TaskListsRepositoryImpl(
    private val tasksApi: TasksApi,
    private val listsApi: TaskListsApi,
    private val tasksDao: TasksDao,
    private val signOutGuard: SignOutGuard,
    private val deviceZone: () -> TimeZone = { TimeZone.currentSystemDefault() }
) : TaskListsRepository {

    override suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        // Asked for again, it may be there already.
        throwIfTaken(tasksAccountId(account), list.name) { !it.path.trimEnd('/').endsWith("/${list.id}") }
        listsApi.createList(homeOf(account), list)
        // Whoever has asked for it brings the lists next, and they would be of nobody.
        session.ensureOpen()
    }

    override suspend fun editList(listId: Long, name: String, color: String): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        val list = listOrThrow(listId)
        if (!list.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
        throwIfTaken(list.accountId, name) { it.id != listId }
        listsApi.editList(list.path, name, color)
        session.save { tasksDao.getList(listId)?.let { tasksDao.updateList(it.copy(name = name, color = color)) } }
    }

    /** Two with the same name could not be told apart, and the web does not let it either. */
    private suspend fun throwIfTaken(accountId: String, name: String, among: (TaskListEntity) -> Boolean) {
        val isTaken = tasksDao.getLists(accountId).filter(among).any { it.name.equals(name, ignoreCase = true) }
        if (isTaken) throw InvalidInputException(UiMessage.TASK_LIST_NAME_TAKEN)
    }

    override suspend fun deleteList(listId: Long): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        listsApi.deleteList(listOrThrow(listId).path)
        session.save { tasksDao.forgetList(listId) }
    }

    override suspend fun orderLists(listIds: List<Long>): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        for ((order, listId) in listIds.withIndex()) {
            // One may have gone meanwhile.
            val list = tasksDao.getList(listId)?.takeIf { it.sortOrder != order } ?: continue
            listsApi.orderList(list.path, order)
            session.save { tasksDao.getList(listId)?.let { tasksDao.updateList(it.copy(sortOrder = order)) } }
        }
    }

    // ==================== Sharing ====================

    override suspend fun getSharees(listId: Long): Result<List<ListSharee>> = suspendRunCatching {
        listsApi.getSharees(listOrThrow(listId).path).sortedBy { it.name.lowercase() }
    }

    override suspend fun findPeople(account: NextcloudAccount, query: String): Result<List<ListSharee>> =
        suspendRunCatching { listsApi.findPeople(homeOf(account), query) }

    override suspend fun share(listId: Long, sharee: ListSharee): Result<Unit> = suspendRunCatching {
        listsApi.share(ownListOrThrow(listId).path, sharee)
    }

    override suspend fun stopSharing(listId: Long, sharee: ListSharee): Result<Unit> = suspendRunCatching {
        listsApi.stopSharing(ownListOrThrow(listId).path, sharee.id)
    }

    // ==================== Trash bin ====================

    override suspend fun getTrash(account: NextcloudAccount): Result<TasksTrash> = suspendRunCatching {
        val trash = listsApi.getTrash(homeOf(account))
        val names = tasksDao.getLists(tasksAccountId(account))
            .associate { it.path.trimEnd('/').substringAfterLast('/') to it.name }
        val lists = trash.lists.map { list ->
            TrashedItem(list.path, list.name, color = list.color, deletedAt = list.deletedAt.toDate(), isList = true)
        }
        val tasks = trash.tasks.mapNotNull { task ->
            val title = fieldsOf(task.ics)?.title ?: return@mapNotNull null
            TrashedItem(task.path, title, listName = names[task.listName], deletedAt = task.deletedAt.toDate())
        }
        TasksTrash(
            items = (lists + tasks).sortedWith(compareByDescending(nullsFirst()) { it.deletedAt }),
            keptDays = trash.keptSeconds?.let { (it / SECONDS_OF_A_DAY).toInt() },
            isThere = trash.isThere
        )
    }

    @OptIn(ExperimentalTime::class)
    private fun String?.toDate(): TaskDate? =
        this?.let(Instant::parseOrNull)?.let { IcsDate.of(it).inZone(deviceZone()) }

    override suspend fun restore(account: NextcloudAccount, itemIds: List<String>): Result<Unit> = suspendRunCatching {
        val home = homeOf(account)
        val deleted = listsApi.getTrash(home).tasks.associateBy { it.path }
        val family = itemIds.flatMap { id -> deleted[id]?.let { familyOf(it, deleted.values) } ?: listOf(id) }
        for (path in family.distinct()) listsApi.restore(home, path)
    }

    /** From the first one it was inside of: the server keeps each one on its own. */
    private fun familyOf(task: RemoteTrashedTask, all: Collection<RemoteTrashedTask>): List<String> {
        val fields = all.mapNotNull { one -> fieldsOf(one.ics)?.let { one to it } }.toMap()
        val byUid = fields.entries.associate { (one, own) -> own.uid to one }
        val above = generateSequence(task) { fields[it]?.parentUid?.let(byUid::get) }.take(MAX_DEPTH).distinct().toList()
        val found = above.asReversed().toMutableList()
        var at = found.indexOf(task)
        while (at < found.size) {
            val uid = fields[found[at++]]?.uid ?: continue
            found += fields.entries.filter { (one, own) -> own.parentUid == uid && one !in found }.map { it.key }
        }
        return found.map { it.path }
    }

    override suspend fun deleteForGood(itemIds: List<String>): Result<Unit> = suspendRunCatching {
        for (path in itemIds) listsApi.deleteForGood(path)
    }

    // ==================== For other apps ====================

    override suspend fun exportList(listId: Long): Result<String> =
        suspendRunCatching { listsApi.export(listOrThrow(listId).path) }

    override suspend fun addressOf(listId: Long): Result<String> =
        suspendRunCatching { listsApi.addressOf(listOrThrow(listId).path) }

    override suspend fun calendarAddress(epochDay: Long): Result<String> = suspendRunCatching {
        listsApi.getCalendarAddress(LocalDate.fromEpochDays(epochDay).toString())
            ?: throw NotPossibleException(UiMessage.TASK_NO_CALENDAR)
    }

    private suspend fun homeOf(account: NextcloudAccount): String {
        val session = signOutGuard.begin()
        val accountId = tasksAccountId(account)
        return tasksDao.getHome(accountId)
            ?: tasksApi.findHome().also { session.save { tasksDao.saveAccount(TasksAccountEntity(accountId, it)) } }
    }

    private suspend fun listOrThrow(listId: Long): TaskListEntity =
        tasksDao.getList(listId) ?: throw NotPossibleException(UiMessage.TASK_NOT_ON_DEVICE)

    private suspend fun ownListOrThrow(listId: Long): TaskListEntity = listOrThrow(listId).also {
        if (it.ownerName != null) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
    }

    private companion object {
        const val SECONDS_OF_A_DAY = 24 * 60 * 60
        const val MAX_DEPTH = 50
    }
}
