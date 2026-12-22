package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** The filters and the search the user has chosen on the open board. */
internal class BoardFilterChoices {

    /**
     * Search inside the board: filters columns and cards by text.
     *
     * It is combined with the other filters instead of replacing them: searching "invoice" within "only mine" is
     * exactly what one expects.
     */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val tags = MutableStateFlow<Set<Label>>(emptySet())
    private val users = MutableStateFlow<Set<Owner>>(emptySet())
    private val status = MutableStateFlow(CardFilterStatus.ALL)
    private val dueDate = MutableStateFlow(DueDateFilter.ALL)

    val current: Flow<BoardFilters> = combine(tags, users, status, dueDate, _searchQuery, ::BoardFilters)

    fun toggleTag(label: Label) = tags.update { if (label in it) it - label else it + label }

    fun toggleUser(user: Owner) = users.update { if (user in it) it - user else it + user }

    fun setStatus(value: CardFilterStatus) {
        status.value = value
    }

    fun setDueDate(value: DueDateFilter) {
        dueDate.value = value
    }

    fun search(query: String) {
        _searchQuery.value = query
    }

    fun clear() {
        _searchQuery.value = ""
        tags.value = emptySet()
        users.value = emptySet()
        status.value = CardFilterStatus.ALL
        dueDate.value = DueDateFilter.ALL
    }
}

internal data class BoardFilters(
    val tags: Set<Label>,
    val users: Set<Owner>,
    val status: CardFilterStatus,
    val dueDate: DueDateFilter,
    val searchQuery: String
) {
    /** For the badge of the filter button. The search has its own field and does not count. */
    val activeCount: Int
        get() = tags.size + users.size +
            (if (status != CardFilterStatus.ALL) 1 else 0) +
            (if (dueDate != DueDateFilter.ALL) 1 else 0)

    /** The columns with only what the filters and the search let through. */
    fun applyTo(stacks: List<Stack>, showArchived: Boolean): List<Stack> =
        search(stacks.map { stack -> stack.copy(cards = stack.cards.filter { allows(it, showArchived) }) }, searchQuery)

    private fun allows(card: Card, showArchived: Boolean): Boolean =
        hasStatus(card, showArchived) && hasTag(card) && hasUser(card) && isDue(card)

    private fun hasStatus(card: Card, showArchived: Boolean): Boolean = when (status) {
        CardFilterStatus.ACTIVE -> card.done.isNullOrEmpty() && !card.archived
        CardFilterStatus.COMPLETED -> !card.done.isNullOrEmpty() && !card.archived
        CardFilterStatus.ARCHIVED -> card.archived
        CardFilterStatus.ALL -> showArchived || !card.archived
    }

    private fun hasTag(card: Card): Boolean =
        tags.isEmpty() || card.labels.orEmpty().any { label -> tags.any { it.id == label.id } }

    private fun hasUser(card: Card): Boolean =
        users.isEmpty() || card.assignedUsers.orEmpty().any { user -> users.any { it.uid == user.participant.uid } }

    private fun isDue(card: Card): Boolean = when (dueDate) {
        DueDateFilter.NO_DUE_DATE -> card.duedate.isNullOrEmpty()
        DueDateFilter.OVERDUE -> DateUtils.isOverdue(card.duedate)
        DueDateFilter.TODAY -> DateUtils.isToday(card.duedate)
        DueDateFilter.WEEK -> DateUtils.isDueWithinDays(card.duedate, 7)
        DueDateFilter.MONTH -> DateUtils.isDueWithinDays(card.duedate, 30)
        DueDateFilter.ALL, DueDateFilter.NO_FILTER -> true
    }
}

/**
 * Applies the search to the already filtered columns.
 *
 * Rules, designed around what one expects when typing:
 * - If the text matches the **column title**, the whole column is shown: you found the list, you
 *   do not want it to also hide its cards.
 * - Otherwise the column keeps only the cards that match (title or description), and if none
 *   match, the column disappears completely. Showing empty columns while searching is noise.
 * - With no text, nothing is touched.
 */
private fun search(stacks: List<Stack>, query: String): List<Stack> {
    val needle = query.trim()
    if (needle.isEmpty()) return stacks
    return stacks.mapNotNull { stack ->
        if (stack.title.contains(needle, ignoreCase = true)) {
            stack
        } else {
            val matching = stack.cards.filter { card ->
                card.title.contains(needle, ignoreCase = true) ||
                    card.description?.contains(needle, ignoreCase = true) == true
            }
            if (matching.isEmpty()) null else stack.copy(cards = matching)
        }
    }
}
