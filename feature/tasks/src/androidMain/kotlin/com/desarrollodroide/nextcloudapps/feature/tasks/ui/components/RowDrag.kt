package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskRow

/**
 * A task that is being dragged among the ones it goes with. The rest make room for it as it passes.
 *
 * @param keyOf the one of the row of a task in [list].
 * @param onDrop with the ones it goes with, in their new order.
 */
@Stable
internal class RowDrag(
    private val list: LazyListState,
    private val keyOf: (taskId: Long) -> Any,
    private val onDrop: (taskId: Long, siblings: List<Long>) -> Unit
) {
    var taskId by mutableStateOf<Long?>(null)
        private set

    /** In the order they are seen in while it is dragged, and after it until the new one comes. */
    var siblings by mutableStateOf<List<Long>>(emptyList())
        private set

    private var before = emptyList<Long>()
    private var startTop = 0
    private var moved by mutableFloatStateOf(0f)

    fun start(taskId: Long, among: List<Long>) {
        startTop = itemOf(taskId)?.offset ?: return
        this.taskId = taskId
        siblings = among
        before = among
        moved = 0f
    }

    fun drag(by: Float) {
        val id = taskId ?: return
        moved += by
        val item = itemOf(id) ?: return
        val center = startTop + moved + item.size / 2f
        val over = siblings.firstOrNull { other ->
            other != id && itemOf(other)?.let { center >= it.offset && center < it.offset + it.size } == true
        } ?: return
        val at = siblings.indexOf(over)
        siblings = (siblings - id).let { it.take(at) + id + it.drop(at) }
    }

    fun drop() {
        val id = taskId ?: return
        taskId = null
        if (siblings != before) onDrop(id, siblings) else forget()
    }

    /** What is told now is how they are. */
    fun forget() {
        if (taskId == null) siblings = emptyList()
    }

    /** How far the row is from where the list puts it. */
    fun offsetOf(taskId: Long): Float =
        if (taskId != this.taskId) 0f else itemOf(taskId)?.let { startTop + moved - it.offset } ?: 0f

    private fun itemOf(taskId: Long) =
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == keyOf(taskId) }
}

/** The ids of the ones that are at the same depth and inside of the same one as [taskId]. */
internal fun List<TaskRow>.siblingsOf(taskId: Long): List<Long> {
    val at = indexOfFirst { it.task.id == taskId }
    if (at < 0) return emptyList()
    val depth = this[at].depth
    val from = (at downTo 0).firstOrNull { this[it].depth < depth }?.plus(1) ?: 0
    val to = (at..lastIndex).firstOrNull { this[it].depth < depth } ?: size
    return subList(from, to).filter { it.depth == depth }.map { it.task.id }
}

/** With [siblings] in that order, each one with the ones it has inside. */
internal fun List<TaskRow>.arranged(siblings: List<Long>): List<TaskRow> {
    val from = indexOfFirst { it.task.id in siblings }
    if (from < 0) return this
    val depth = this[from].depth
    val groups = mutableMapOf<Long, MutableList<TaskRow>>()
    var last: MutableList<TaskRow>? = null
    var to = from
    while (to < size && this[to].depth >= depth) {
        val row = this[to++]
        if (row.depth == depth) last = mutableListOf<TaskRow>().also { groups[row.task.id] = it }
        last?.add(row)
    }
    // Something has changed meanwhile: how they are now is what counts.
    if (groups.keys != siblings.toSet()) return this
    return take(from) + siblings.flatMap(groups::getValue) + drop(to)
}
