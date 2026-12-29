package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksPreferencesRepository

/** How the user likes to see the tasks, for the next time. */
class TasksPreferencesUseCase(private val preferences: TasksPreferencesRepository) {

    val sortBy: String? get() = preferences.sortBy
    val isSortReversed: Boolean get() = preferences.isSortReversed

    fun saveOrder(sortBy: String, isReversed: Boolean) {
        preferences.sortBy = sortBy
        preferences.isSortReversed = isReversed
    }

    var defaultListId: Long? by preferences::defaultListId
    var views: Map<String, String> by preferences::views
}
