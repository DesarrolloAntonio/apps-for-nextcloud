package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksPreferencesRepository
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set

class TasksPreferencesRepositoryImpl(private val settings: Settings) : TasksPreferencesRepository {

    override var sortBy: String?
        get() = settings.getStringOrNull(SORT_BY)
        set(value) {
            if (value == null) settings.remove(SORT_BY) else settings[SORT_BY] = value
        }

    override var isSortReversed: Boolean
        get() = settings.getBoolean(IS_SORT_REVERSED, false)
        set(value) {
            settings[IS_SORT_REVERSED] = value
        }

    override var defaultListId: Long?
        get() = settings.getLongOrNull(DEFAULT_LIST)
        set(value) {
            if (value == null) settings.remove(DEFAULT_LIST) else settings[DEFAULT_LIST] = value
        }

    /** `TODAY=ALWAYS,WEEK=NEVER` */
    override var views: Map<String, String>
        get() = settings.getStringOrNull(VIEWS).orEmpty().split(',').filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        set(value) {
            settings[VIEWS] = value.entries.joinToString(",") { "${it.key}=${it.value}" }
        }

    private companion object {
        const val SORT_BY = "tasks_sort_by"
        const val IS_SORT_REVERSED = "tasks_sort_reversed"
        const val DEFAULT_LIST = "tasks_default_list"
        const val VIEWS = "tasks_views"
    }
}
