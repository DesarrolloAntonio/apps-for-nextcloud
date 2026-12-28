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

    internal fun toNewTask(): NewTask? = listId?.let {
        NewTask(listId = it, title = title, dates = dates, priority = priority, tags = tags, parentId = parentId)
    }

    private companion object {
        val TAG = Regex("(?:^|\\s)+#([^\\s#]+)")
    }
}
