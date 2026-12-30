package com.desarrollodroide.nextcloudapps.domain.usecase.cospend

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.limit
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import kotlinx.coroutines.flow.Flow

/**
 * The projects and their expenses.
 *
 * What the server would refuse is said here, while the form is still open. Without a connection it would only be known
 * hours later.
 */
class ManageBillsUseCase(private val repository: CospendRepository) {

    fun observeProjects(account: NextcloudAccount): Flow<List<CospendProject>> = repository.observeProjects(account)

    fun observeBills(account: NextcloudAccount, projectId: String): Flow<List<CospendBill>> =
        repository.observeBills(account, projectId)

    /**
     * Returns the id of the expense.
     *
     * @param before what the user had in front when they started, for one that already exists.
     * @param insteadOf the one that a new one takes the place of, because someone deleted it meanwhile.
     */
    suspend fun save(
        account: NextcloudAccount,
        project: CospendProject,
        draft: CospendBillDraft,
        before: CospendBillDraft? = null,
        insteadOf: Long? = null
    ): Result<Long> = suspendRunCatching {
        if (!project.canEditBills) throw NotPossibleException(UiMessage.PROJECT_NOT_ALLOWED)
        if (draft.amount?.isFinite() != true) throw InvalidInputException(UiMessage.EXPENSE_AMOUNT_REQUIRED)
        // Only what the user touches: what is already there is as good as the server thinks it is.
        val isPayerNew = before == null || draft.payerId != before.payerId
        if (isPayerNew && draft.payerId?.let(project::member) == null) {
            throw InvalidInputException(UiMessage.EXPENSE_PAYER_REQUIRED)
        }
        if (draft.owerIds.isEmpty()) throw InvalidInputException(UiMessage.EXPENSE_OWERS_REQUIRED)
        val clean = draft.copy(what = draft.what.trim(), comment = draft.comment.trimEnd())
        if (clean.what != before?.what) limit(clean.what, MAX_NAME)
        if (clean.comment != before?.comment) limit(clean.comment, project.maxComment)

        val id = draft.id
        if (id == null || before == null) {
            repository.addBill(account, project.id, clean, insteadOf)
        } else {
            // As it goes itself: a space at the end that the form takes away is not something the user has written.
            val start = before.copy(what = before.what.trim(), comment = before.comment.trimEnd())
            repository.changeBill(account, clean, start)
            id
        }
    }

    suspend fun moveToBin(account: NextcloudAccount, billId: Long): Result<Unit> =
        suspendRunCatching { repository.moveToBin(account, billId) }

    suspend fun putBack(account: NextcloudAccount, billId: Long): Result<Unit> =
        suspendRunCatching { repository.putBack(account, billId) }

    private companion object {
        const val MAX_NAME = 300
    }
}
