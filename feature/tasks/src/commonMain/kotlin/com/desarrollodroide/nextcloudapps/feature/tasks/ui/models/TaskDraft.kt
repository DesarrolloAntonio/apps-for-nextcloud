package com.desarrollodroide.nextcloudapps.feature.tasks.ui.models

import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates

/**
 * A task while it is being written, before there is one.
 *
 * @property text what is written, where a word that starts with `#` is a tag, as on the web.
 * @property parentId the task it goes inside of.
 */
data class TaskDraft(
    val text: String = "",
    val listId: Long? = null,
    val dates: TaskDates = TaskDates(),
    val priority: Int = 0,
    val parentId: Long? = null
) {
    val tags: List<String> get() = TAG.findAll(text).map { it.groupValues[1] }.distinct().toList()

    val title: String
        get() {
            val withoutTags = text.replace(TAG, "").trim()
            // With nothing but tags, they are what there is to do.
            return withoutTags.ifEmpty { tags.joinToString(" ") }
        }

    val isReady: Boolean get() = listId != null && title.isNotBlank()

    /**
     * One for each line that is written, as when a list is pasted. The ones further in go inside the one before. What
     * they have in front, as a dash or a box, is not of the task.
     */
    val lines: List<Line>
        get() {
            val above = mutableListOf<Pair<Int, Int>>()
            return text.lines().filter { it.isNotBlank() }.mapIndexed { index, line ->
                val indent = line.takeWhile { it.isWhitespace() }.sumOf { if (it == '\t') TAB else 1 }
                while (above.isNotEmpty() && above.last().first >= indent) above.removeAt(above.lastIndex)
                val parent = above.lastOrNull()?.second
                above += indent to index
                Line(copy(text = line.replace(BULLET, "").trim()), parent)
            }.let { all -> if (all.any { !it.draft.isReady }) emptyList() else all }
        }

    /** @property parent which of the lines it goes inside of. */
    data class Line(val draft: TaskDraft, val parent: Int?)

    internal fun toNewTask(): NewTask? = listId?.let {
        NewTask(listId = it, title = title, dates = dates, priority = priority, tags = tags, parentId = parentId)
    }

    private companion object {
        val TAG = Regex("(?:^|\\s)+#([^\\s#]+)")
        val BULLET = Regex("^\\s*(?:[-+*•]\\s+)?(?:\\[[ xX]?]\\s*)?")
        const val TAB = 4
    }
}
