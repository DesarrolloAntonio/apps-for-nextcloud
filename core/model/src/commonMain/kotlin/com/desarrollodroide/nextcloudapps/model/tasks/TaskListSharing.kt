package com.desarrollodroide.nextcloudapps.model.tasks

/**
 * Who a list is shared with, or may be.
 *
 * @property id the one the server knows them by: `principal:principals/users/ana`.
 */
data class ListSharee(val id: String, val name: String, val kind: Kind, val canWrite: Boolean = false) {
    enum class Kind { PERSON, GROUP, TEAM }
}

/**
 * Something that was deleted, and can still be recovered.
 *
 * @property id where it is on the server.
 * @property listName the list it was in; null for a list.
 * @property deletedAt null if the server does not tell it.
 */
data class TrashedItem(
    val id: String,
    val title: String,
    val listName: String? = null,
    val color: String? = null,
    val deletedAt: TaskDate? = null,
    val isList: Boolean = false
)

/**
 * @property keptDays after how many days what is in it is deleted for good; null if the server does not tell it.
 * @property isThere whether the server has a trash bin at all.
 */
data class TasksTrash(
    val items: List<TrashedItem> = emptyList(),
    val keptDays: Int? = null,
    val isThere: Boolean = true
)
