package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksDao
import com.desarrollodroide.nextcloudapps.data.repository.tasks.FakeTasksServer
import com.desarrollodroide.nextcloudapps.data.repository.tasks.TasksRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.tasks.taskFile
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * The device and the server change the same tasks at random while the network fails. In the end both have to say the
 * same, with no task twice and with everything written here, unless somebody changed or deleted it afterwards.
 */
class TasksChaosTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")

    private inner class World(seed: Int) {
        val random = Random(seed)
        val server = FakeTasksServer()
        val dao = FakeTasksDao()
        var now = 1_800_000_000_000L
        val guard = SignOutGuard()
        val sync = TasksSyncManager(server, dao, guard) { now }
        val repository = TasksRepositoryImpl(dao, { TimeZone.UTC }) { now }
        val log = mutableListOf<String>()

        /** The last notes written here of each task, while nobody else has had to do with them. */
        val written = mutableMapOf<String, String>()
        val opened = mutableMapOf<String, String>()
        var words = 0
        var lastUndo: Pair<TaskUndo, Map<String, String>>? = null

        suspend fun tasks(): List<Task> = repository.observeTasks(account).first()
        fun files() = listOf("home", "lab")
            .flatMap { list -> server.files(list).map { Triple(list, it.key, it.value) } }
        fun uidOf(ics: String) = ics.substringAfter("UID:").substringBefore("\r\n")
        fun notesOf(ics: String) = ics.substringAfter("DESCRIPTION:", "").substringBefore("\r\n")

        /** The day the one that repeats is for, and how many times are left. */
        fun courseOf(ics: String) = ics.substringAfter("DUE;VALUE=DATE:").substringBefore("\r\n").toInt() to
            ics.substringAfter("COUNT=").substringBefore("\r\n").toInt()

        /** What somebody else changes or deletes after having seen it is not lost here. */
        fun seenByOthers(ics: String) {
            if (written[uidOf(ics)]?.let { it in notesOf(ics) } == true) written.remove(uidOf(ics))
        }

        suspend fun step() {
            now += 20_000
            val task = tasks().randomOrNull(random)
            val file = files().randomOrNull(random)
            when (val dice = random.nextInt(125)) {
                in 0..17 -> if (task != null) {
                    val notes = "note${++words}"
                    log += "here: ${task.uid} notes $notes"
                    if (repository.changeTask(task.id, TaskChange.Notes(notes)).isSuccess) written[task.uid] = notes
                }
                in 18..19 -> if (task != null) {
                    val tags = (task.tags + "tag${random.nextInt(4)}").shuffled(random).drop(random.nextInt(2))
                    log += "here: ${task.uid} tags $tags"
                    repository.changeTask(task.id, TaskChange.Tags(tags, from = task.tags)).getOrThrow()
                }
                in 20..21 -> if (task != null) {
                    // It was opened before whatever has come since.
                    val notes = "note${++words}\r\n\u000B"
                    val from = opened.getOrPut(task.uid) { task.notes }
                    log += "here: ${task.uid} notes note$words, written on '$from'"
                    repository.changeTask(task.id, TaskChange.Notes(notes, from)).getOrThrow()
                    written[task.uid] = "note$words"
                    opened.remove(task.uid)
                }
                in 22..25 -> if (task != null) {
                    opened[task.uid] = task.notes
                    log += "here: ${task.uid} renamed"
                    repository.changeTask(task.id, TaskChange.Title("title${++words}"))
                }
                in 26..31 -> if (task != null) {
                    log += "here: ${task.uid} done ${!task.isClosed}"
                    val before = written.toMap()
                    repository.setDone(task.id, !task.isClosed).onSuccess { lastUndo = it to before }
                }
                in 32..37 -> if (task != null) {
                    val list = dao.lists.value.random(random)
                    log += "here: ${task.uid} to ${list.name}"
                    repository.moveTask(task.id, list.id)
                }
                in 38..42 -> if (task != null) {
                    log += "here: ${task.uid} deleted"
                    val before = written.toMap()
                    repository.deleteTask(task.id).onSuccess { undo ->
                        val ids = (undo as TaskUndo.Deletion).taskIds
                        dao.tasks.value.filter { it.id in ids }.forEach { written.remove(it.uid) }
                        lastUndo = undo to before
                        now -= 19_999
                    }
                }
                in 43..45 -> lastUndo?.let { (undo, _) ->
                    log += "here: taken back"
                    repository.undo(undo)
                    lastUndo = null
                }
                in 46..49 -> {
                    log += "here: new task"
                    val parent = task?.takeIf { random.nextBoolean() }
                    val list = parent?.listId ?: dao.lists.value.random(random).id
                    repository.addTask(account, NewTask(list, "new${++words}", parentId = parent?.id))
                }
                in 50..51 -> files().firstOrNull { uidOf(it.third) == "r" }?.let { (list, name, ics) ->
                    val (day, left) = courseOf(ics)
                    if (left == 1 && "STATUS:COMPLETED" !in ics) {
                        log += "there: r done for the last time"
                        val open = ics.lines().filterNot { it.startsWith("STATUS") || it.startsWith("COMPL") }
                        val end = "STATUS:COMPLETED\r\nCOMPLETED:20270101T000000Z\r\nEND:VTODO"
                        server.put(list, name, open.joinToString("\r\n").replace("END:VTODO", end))
                    }
                    if (left > 1) {
                        log += "there: r done for the $day"
                        val next = ics.replace("$day", "${day + 1}").replace("COUNT=$left", "COUNT=${left - 1}")
                        server.put(list, name, next)
                    }
                }
                in 52..57 -> if (file != null) {
                    log += "there: ${uidOf(file.third)} notes"
                    seenByOthers(file.third)
                    val lines = file.third.split("\r\n").filterNot { it.startsWith("DESCRIPTION") }
                    val at = lines.indexOf("END:VTODO")
                    val ics = (lines.take(at) + "DESCRIPTION:there${++words}" + lines.drop(at)).joinToString("\r\n")
                    server.put(file.first, file.second, ics)
                }
                in 58..62 -> if (file != null) {
                    log += "there: ${uidOf(file.third)} deleted"
                    seenByOthers(file.third)
                    server.delete(file.first, file.second)
                }
                in 63..66 -> if (file != null) {
                    val to = if (file.first == "home") "lab" else "home"
                    if (server.files(to).values.none { uidOf(it) == uidOf(file.third) }) {
                        log += "there: ${uidOf(file.third)} to $to"
                        server.moveElsewhere(file.first, file.second, to)
                    }
                }
                in 67..70 -> {
                    log += "network: the next answer is lost"
                    server.afterwards = { server.afterwards = {}; throw RuntimeException("offline") }
                }
                in 71..74 -> {
                    val left = random.nextInt(4)
                    log += "network: fails after $left"
                    var count = 0
                    server.before = {
                        if (count++ == left) {
                            server.before = {}
                            throw when (random.nextInt(3)) {
                                0 -> RuntimeException("offline")
                                1 -> HttpException(500, "busy")
                                // Also what a 404 that is not of the server is taken for.
                                else -> HttpException(503, "away")
                            }
                        }
                    }
                }
                in 75..79 -> answerOne()
                in 100..124 -> if (task != null) changeAnything(task)
                else -> {
                    log += if (dice % 2 == 0) "push" else "sync"
                    if (dice % 2 == 0) sync.pushPending(account) else sync.sync(account)
                }
            }
        }

        /** What is of the task and not of what is written in it. How `r` repeats is counted at the end. */
        private suspend fun changeAnything(task: Task) {
            val other = tasks().random(random)
            val change = when (val which = random.nextInt(13)) {
                0 -> TaskChange.Pinned(!task.pinned)
                1 -> TaskChange.Location("place${++words}")
                2 -> TaskChange.Url("https://c/${++words}")
                3 -> TaskChange.Access(TaskAccess.entries.random(random))
                4 -> TaskChange.SubtasksHidden(!task.hidesSubtasks)
                5 -> TaskChange.ClosedSubtasksHidden(!task.hidesClosedSubtasks)
                6 -> TaskChange.Reminders(
                    task.reminders.drop(random.nextInt(2)) + TaskReminder(random.nextInt(4) * 10), task.reminders
                )
                7 -> TaskChange.Repeat(
                    TaskRepeat(TaskRepeat.Frequency.entries[random.nextInt(4)]).takeIf { random.nextInt(3) > 0 }
                )
                else -> {
                    log += "here: ${task.uid} other thing $which with ${other.uid}"
                    when (which) {
                        8 -> repository.setStatus(task.id, TaskStatus.entries.random(random))
                        9 -> repository.setPercent(task.id, random.nextInt(11) * 10)
                        10 -> repository.nestTask(task.id, other.id.takeIf { random.nextBoolean() })
                        11 -> if (tasks().size < 12) repository.duplicateTask(task.id)
                        else -> repository.arrangeTasks(task.id, tasks().map { it.id }.shuffled(random))
                    }
                    return
                }
            }
            if (task.uid == "r" && change is TaskChange.Repeat) return
            log += "here: ${task.uid} $change"
            if (change is TaskChange.Repeat && task.due == null) {
                repository.changeTask(task.id, TaskChange.Dates(TaskDates(due = TaskDate(20_818))))
            }
            repository.changeTask(task.id, change).getOrThrow()
        }

        /** With the answer that loses nothing. */
        suspend fun answerOne(): Boolean {
            val problem = repository.observeProblems(account).first().firstOrNull() ?: return false
            val answer = when (problem.kind) {
                TaskProblem.Kind.CHANGED_ON_BOTH_SIDES -> TaskAnswer.KeepBoth
                TaskProblem.Kind.DELETED_ELSEWHERE -> TaskAnswer.CreateAgain
                else -> TaskAnswer.TryAgain
            }
            log += "here: ${problem.task.uid} ${problem.kind} -> $answer"
            repository.answer(problem.task.id, answer).getOrThrow()
            return true
        }

        suspend fun settle() {
            server.before = {}
            server.afterwards = {}
            repeat(12) {
                now += 20_000
                sync.sync(account)
                while (answerOne()) Unit
            }
        }
    }

    @Test
    fun `whatever happens both sides end up the same and nothing written is lost`() = runTest(timeout = 10.minutes) {
        repeat(ROUNDS) { seed ->
            val world = World(seed)
            with(world) {
                server.addList("home")
                server.addList("lab")
                server.put("home", "p", taskFile("p", "p"))
                server.put("home", "c", taskFile("c", "c", "RELATED-TO:p\r\n"))
                server.put("lab", "x", taskFile("x", "x"))
                val repeats = "DUE;VALUE=DATE:$FIRST_DAY\r\nRRULE:FREQ=DAILY;COUNT=$TIMES\r\n"
                server.put("lab", "r", taskFile("r", "r", repeats))
                sync.sync(account)
                try {
                    repeat(STEPS) { step() }
                    settle()
                    check()
                } catch (e: Throwable) {
                    throw AssertionError("Seed $seed: ${e.message}\n${log.joinToString("\n")}", e)
                }
            }
        }
    }

    private suspend fun World.check() {
        val left = dao.tasks.value.filter { it.syncStatus != TaskSyncStatus.SYNCED }
        assertTrue(left.isEmpty(), "Not settled: ${left.map { it.uid to it.syncStatus }}")
        val files = files().map { it.third }
        assertEquals(files.sorted(), dao.tasks.value.map { it.baseIcs.orEmpty() }.sorted(), "Not the same")
        val twice = files.groupBy { uidOf(it) }.filterValues { it.size > 1 }.keys
        assertTrue(twice.isEmpty(), "Twice: $twice")
        for (ics in files.filter { uidOf(it) == "r" }) {
            val (day, left) = courseOf(ics)
            assertEquals(TIMES - left, day - FIRST_DAY, "The one that repeats has lost count")
            assertTrue("STATUS:COMPLETED" !in ics || left == 1, "The one that repeats has ended")
        }
        for ((uid, notes) in written) {
            assertTrue(files.any { uidOf(it) == uid && notes in notesOf(it) }, "Lost: $notes of $uid")
        }
    }

    private companion object {
        const val ROUNDS = 400
        const val STEPS = 40

        const val FIRST_DAY = 20270101
        const val TIMES = 6
    }
}
