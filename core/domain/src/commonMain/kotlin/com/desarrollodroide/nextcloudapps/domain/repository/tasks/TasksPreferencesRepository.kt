package com.desarrollodroide.nextcloudapps.domain.repository.tasks

/** How the user likes to see the tasks on this device. The names are the ones of whoever shows them. */
interface TasksPreferencesRepository {
    var sortBy: String?
    var isSortReversed: Boolean

    /** The list the new tasks go to when nothing else says it; null for the last one that was chosen. */
    var defaultListId: Long?

    /** When each of the views that gather tasks of every list is seen, by its name. */
    var views: Map<String, String>
}
