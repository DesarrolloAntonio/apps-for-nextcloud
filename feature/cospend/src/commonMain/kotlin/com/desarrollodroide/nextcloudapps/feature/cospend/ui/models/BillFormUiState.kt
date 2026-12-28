package com.desarrollodroide.nextcloudapps.feature.cospend.ui.models

import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.isSharedEqually
import com.desarrollodroide.nextcloudapps.model.cospend.sharesOf
import com.desarrollodroide.nextcloudapps.model.text.UiText

/**
 * @property isReady the project has been read, and the expense too if it is not a new one.
 * @property original what the form had when it opened.
 * @property isGone someone has deleted the expense while the user was writing. Saving adds it again.
 * @property savedId the expense is saved: the form has nothing else to do.
 */
data class BillFormUiState(
    val isReady: Boolean = false,
    val project: CospendProject? = null,
    val draft: CospendBillDraft = CospendBillDraft(),
    val original: CospendBillDraft = CospendBillDraft(),
    val isGone: Boolean = false,
    val isSaving: Boolean = false,
    val savedId: Long? = null,
    val error: UiText? = null,
) {
    val isNew: Boolean get() = original.id == null
    /** Something would be lost by leaving. */
    val hasChanges: Boolean get() = isReady && savedId == null && draft != original

    /** Once it is saved there is nothing else to save. */
    val canSave: Boolean get() = isReady && !isSaving && savedId == null

    /** The active members, and the ones that left but are already in this expense. */
    val members: List<CospendMember>
        get() {
            val there = original.owerIds.toSet() + setOfNotNull(original.payerId)
            return project?.members.orEmpty().filter { it.isActive || it.id in there }
        }

    /** How much is for each one. */
    val shares: Map<Long, Double>
        get() = project?.sharesOf(draft.amount ?: 0.0, draft.owerIds).orEmpty()

    /** Everyone pays the same: there is nothing to say about weights. */
    val isEqual: Boolean get() = project?.isSharedEqually(draft.owerIds) ?: true
}
