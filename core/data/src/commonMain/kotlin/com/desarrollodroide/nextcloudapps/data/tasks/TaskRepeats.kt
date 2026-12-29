package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** When something is done and in which zone, for what depends on it. */
internal class Moment(val at: IcsDate, val device: TimeZone) {
    companion object {
        @OptIn(ExperimentalTime::class)
        fun now() = Moment(IcsDate.of(Clock.System.now()), TimeZone.currentSystemDefault())
    }
}

/** How far a task has got. In one that repeats it is a single thing: its date says which of the times it is for. */
internal data class Course(val dates: TaskEdits.Dates, val progress: TaskEdits.Progress, val repeat: String?)

internal val TaskEdits.course get() = Course(dates, progress, repeat)

private val TaskEdits.isClosed: Boolean
    get() = progress.status == TaskStatus.COMPLETED || progress.status == TaskStatus.CANCELLED

private fun TaskEdits.dayIn(device: TimeZone): LocalDate? = (dates.due ?: dates.start)?.dayIn(device)

/**
 * The task once it is done: closed or, if it repeats, open again for its next date, as on the web. Closing it would be
 * the end of all the times it is still to come, so that is only for the last one.
 *
 * @param ics its file, for what tells how it repeats and is not in the edits.
 * @return null if how it repeats is not understood.
 */
internal fun TaskEdits.done(ics: String?, moment: Moment): TaskEdits? {
    val device = moment.device
    val closed = copy(progress = TaskEdits.Progress(TaskStatus.COMPLETED, 100, moment.at))
    if (repeat == null) return closed
    val rule = if (isPlain(ics)) RepeatRule.parse(repeat) else null
    rule ?: return null
    // Without a date there is nothing to count from.
    val date = dates.due ?: dates.start ?: return closed
    if (rule.count == 1) return closed
    val day = date.dayIn(device)
    val next = rule.nextAfter(day) ?: return closed
    val days = next.toEpochDays() - day.toEpochDays()
    if (rule.until != null && !date.plusDays(days, device).isWithin(rule.until, device)) return closed
    val start = dates.start?.plusDays(days, device)
    val due = dates.due?.plusDays(days, device)
    // In the night the clocks change, an hour that does not exist may put one past the other.
    val isTurned = start != null && due != null && start.isAfter(due, device)
    return copy(
        dates = TaskEdits.Dates(start, if (isTurned) start else due),
        progress = TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null),
        repeat = rule.count?.let { repeat.withCount(it - 1) } ?: repeat
    )
}

// ==================== Both sides ====================

/**
 * How far the task has got after changing on this device and on the server.
 *
 * If here it was only done, that is what is taken to the version of the server, as many times as it was still left for
 * the same days: whatever changed there in how it repeats counts, and what was done on both sides counts once.
 *
 * @param before the last version both had, in [baseIcs], and [theirs] the one of the server now, in [serverIcs].
 */
internal fun mergeCourse(
    before: TaskEdits,
    mine: TaskEdits,
    theirs: TaskEdits,
    baseIcs: String?,
    serverIcs: String?,
    moment: Moment
): Course {
    if (mine.course == before.course) return theirs.course
    if (before.isRepeatChosenIn(mine)) return courseChosen(before, mine, theirs, moment)
    val progress = if (mine.progress == before.progress) theirs.progress else mine.progress
    if (mine.dates == before.dates && mine.repeat == before.repeat && mine.progress.status != TaskStatus.COMPLETED) {
        // Here it was only said how far it has got, and that is of no use for the next time. Cancelled, it is for all.
        val isOver = mine.progress.status != TaskStatus.CANCELLED && before.repeat != null &&
            before.daysDone(theirs, baseIcs, moment, mindsCount = false).orEmpty().isNotEmpty()
        return if (isOver) theirs.course else theirs.course.copy(progress = progress)
    }
    if (before.repeat == null && theirs.repeat == null) {
        return Course(
            dates = if (mine.dates == before.dates) theirs.dates else mine.dates,
            progress = progress,
            repeat = null
        )
    }
    val isTheSameSeries = repetitionOf(baseIcs)?.others == repetitionOf(serverIcs)?.others &&
        repeatsTheSame(before.repeat, theirs.repeat)
    if (theirs.course == before.course && isTheSameSeries) return mine.course

    val days = if (before.repeat != null) before.daysDone(mine, baseIcs, moment) else {
        listOf(before.dayIn(moment.device)).takeIf { mine.isClosed && !before.isClosed }
    }
    if (days != null) {
        // With another day that being done does not explain, it is the same time put off.
        val isPutOff = isTheSameSeries && theirs.dates != before.dates && !theirs.isClosed &&
            before.daysDone(theirs, baseIcs, moment, mindsCount = false) == null
        return theirs.doneFor(days, isPutOff, serverIcs, moment).course
    }
    if (!isTheSameSeries || mine.isBefore(theirs, moment.device)) return theirs.course
    // Another day was chosen here. The times that were done there meanwhile are not left any more.
    return Course(mine.dates, progress, mergeCount(before.repeat, mine.repeat, theirs.repeat))
}

/** Whether how it repeats was chosen in [later], and it is not only that it was done some times, or that taken back. */
internal fun TaskEdits.isRepeatChosenIn(later: TaskEdits): Boolean {
    if (repeat == later.repeat) return false
    if (!repeatsTheSame(repeat, later.repeat)) return true
    val left = repeat?.let(RepeatRule::parse)?.count
    val leftLater = later.repeat?.let(RepeatRule::parse)?.count
    if (left == null || leftLater == null) return left != leftLater
    // Being done takes some off, and taking that back puts them again: but then the day is another one too.
    return dates == later.dates && progress == later.progress
}

/** With how it repeats as it was chosen here, and as far as it has got on the side that got further. */
private fun courseChosen(before: TaskEdits, mine: TaskEdits, theirs: TaskEdits, moment: Moment): Course {
    val isDoneThere = before.repeat == null && theirs.isClosed && !before.isClosed && !mine.isClosed
    // It was for once when it was done there, and that was the first time.
    if (isDoneThere && mine.repeat != null) return (mine.done(null, moment) ?: mine).course
    val isBehind = theirs.dates != before.dates && mine.isBefore(theirs, moment.device)
    val dates = if (mine.dates == before.dates || isBehind) theirs.dates else mine.dates
    val hasDay = dates.start != null || dates.due != null
    return Course(
        dates = if (mine.repeat != null && !hasDay) mine.dates else dates,
        progress = if (mine.progress == before.progress) theirs.progress else mine.progress,
        repeat = mine.repeat
    )
}

/** The days it was done for from here to [later]. Null if that is not all that happened to it. */
private fun TaskEdits.daysDone(
    later: TaskEdits,
    ics: String?,
    moment: Moment,
    mindsCount: Boolean = true
): List<LocalDate?>? {
    var step = this
    val days = mutableListOf<LocalDate?>()
    while (days.size <= MAX_TIMES) {
        val isThere = step.dates == later.dates && step.isClosed == later.isClosed &&
            (!mindsCount || step.repeat == later.repeat)
        if (isThere) return days
        if (step.isClosed) return null
        days += step.dayIn(moment.device)
        step = step.done(ics, moment) ?: return null
    }
    return null
}

private fun TaskEdits.doneFor(days: List<LocalDate?>, isPutOff: Boolean, ics: String?, moment: Moment): TaskEdits {
    var step = this
    for (day in days) {
        if (step.isClosed) break
        val now = step.dayIn(moment.device)
        val isLeft = isPutOff || now == null || day == null || now <= day
        if (isLeft) step = step.done(ics, moment) ?: break
    }
    return step
}

private fun TaskEdits.isBefore(other: TaskEdits, device: TimeZone): Boolean {
    val mine = dayIn(device) ?: return true
    val theirs = other.dayIn(device) ?: return false
    // For the same day, the one that says that it is over.
    return mine < theirs || mine == theirs && other.isClosed
}

/** How many times are left: as on the side that changed it or, if both did, the least. */
private fun mergeCount(before: String?, mine: String?, theirs: String?): String? = when {
    mine == before -> theirs
    theirs == before -> mine
    else -> listOf(mine, theirs).minByOrNull { it?.let(RepeatRule::parse)?.count ?: Int.MAX_VALUE }
}

/**
 * Whether here it was only done, and so there is nothing chosen in its dates. In one that repeats every day, any other
 * day could be so: unless how many are left tells it, only one time is taken for granted.
 */
internal fun TaskEdits.isOnlyDoneIn(later: TaskEdits, ics: String?): Boolean {
    val times = if (repeat == null) return false else daysDone(later, ics, Moment.now())?.size ?: return false
    return times <= 1 || repeat != later.repeat
}

// ==================== How it repeats ====================

/** @property others what tells on which days it is, besides its rule. */
private class Repetition(val others: List<String>)

/** Whether its rule is all there is to how it repeats, or there is none yet. The rest is not understood here. */
internal fun isPlain(ics: String?): Boolean = ics == null || repetitionOf(ics)?.others?.isEmpty() == true

private fun repetitionOf(ics: String?): Repetition? {
    val document = try {
        ics?.let(IcsDocument::parse)
    } catch (_: IcsFormatException) {
        null
    }
    val todo = document?.todo ?: return null
    val rules = todo.linesNamed("RRULE")
    val others = rules.drop(1) + listOf("RDATE", "EXDATE", "EXRULE").flatMap(todo::linesNamed)
    return Repetition(others.map { it.whole } + listOf("Changed apart").filter { document.hasExceptions })
}

/** Whether both repeat in the same way, however they are written and however many times are left. */
internal fun repeatsTheSame(rule: String?, other: String?): Boolean {
    if (rule == null || other == null) return rule == other
    val one = RepeatRule.parse(rule)
    val another = RepeatRule.parse(other)
    return if (one != null && another != null) one.isLike(another) else rule.withCount(1) == other.withCount(1)
}

private fun String.withCount(count: Int) = replace(COUNT, "$1$count")

private val COUNT = Regex("(COUNT=)\\d+", RegexOption.IGNORE_CASE)

/** More than anybody does a task without looking at the server. */
private const val MAX_TIMES = 100
