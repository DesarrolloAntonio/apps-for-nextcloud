package com.desarrollodroide.nextcloudapps.model.tasks

/**
 * A list of tasks: a calendar of the server that admits them.
 *
 * @property color `#RRGGBB`, or null if it has none.
 * @property ownerName who shares it, or null if it belongs to the user.
 */
data class TaskList(
    val id: Long,
    val name: String,
    val color: String? = null,
    val order: Int = 0,
    val canWrite: Boolean = true,
    val ownerName: String? = null
) {
    val isShared: Boolean get() = ownerName != null

    /** The private tasks of a list somebody shares can be seen, but only the owner can change them. */
    fun allowsChanging(task: Task): Boolean = canWrite && (task.isPublic || !isShared)
}
