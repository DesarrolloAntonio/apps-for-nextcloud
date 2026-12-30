package com.desarrollodroide.nextcloudapps.feature.cospend.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.billName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.memberName
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.moneyText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttentionProblem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttentionSheet
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictChoice
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConflictOption
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendField
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProblem
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The changes that could not go up on their own, of [projectId] or, if it is null, of every project. */
@Composable
fun CospendAttentionSheet(
    state: CospendUiState,
    projectId: String?,
    onAnswer: (CospendAttention, CospendAnswer) -> Unit,
    onDismiss: () -> Unit,
) {
    // The error is the one of the last that was tried, not of all.
    var triedRef by rememberSaveable { mutableStateOf<String?>(null) }
    val items = state.attentionIn(projectId)
    AttentionSheet(
        title = pluralStringResource(R.plurals.cospend_expenses_need_you, items.size, items.size),
        items = items,
        key = { it.ref },
        onDismiss = onDismiss
    ) { item ->
        val answer = { answer: CospendAnswer ->
            triedRef = item.ref
            onAnswer(item, answer)
        }
        val isAnswering = state.answeringRef == item.ref
        val error = state.answerError?.takeIf { triedRef == item.ref && !isAnswering }?.asString()
        val project = state.project(item.projectId) ?: CospendProject(item.projectId, item.projectName)
        val mine = item.mine
        val server = item.server
        val modifier = Modifier.testTag("co_attention_${item.problem.name.lowercase()}")
        if (item.problem == CospendProblem.CLASH && mine != null && server != null) {
            ConflictChoice(
                title = titleOf(mine, project),
                mine = mine.text(item.fields, project),
                server = server.text(item.fields, project),
                isResolving = isAnswering,
                error = error,
                canKeepBoth = item.canKeepBoth,
                onResolve = { option ->
                    answer(
                        when (option) {
                            ConflictOption.MINE -> CospendAnswer.MINE
                            ConflictOption.SERVER -> CospendAnswer.SERVER
                            ConflictOption.BOTH -> CospendAnswer.BOTH
                        }
                    )
                },
                modifier = modifier
            )
        } else {
            val way = wayOut(item.problem)
            AttentionProblem(
                title = if (mine != null) titleOf(mine, project) else item.projectName,
                text = whatHappened(item),
                detail = mine?.text(item.fields, project),
                isAnswering = isAnswering,
                error = error,
                actionText = way?.let { stringResource(it.first) },
                onAction = { way?.let { answer(it.second) } },
                onDiscard = { answer(CospendAnswer.DISCARD) },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun titleOf(bill: CospendBill, project: CospendProject): String =
    "${billName(bill.what)} · ${moneyText(bill.amount, project.currency)}"

/** What can be done besides letting the change go. */
private fun wayOut(problem: CospendProblem): Pair<Int, CospendAnswer>? = when (problem) {
    CospendProblem.IN_BIN -> R.string.cospend_put_back_with_my_change to CospendAnswer.PUT_BACK
    CospendProblem.ERASED -> R.string.cospend_add_again to CospendAnswer.ADD_AGAIN
    CospendProblem.REFUSED, CospendProblem.NOT_ALLOWED, CospendProblem.STUCK ->
        UiR.string.common_try_again to CospendAnswer.RETRY
    CospendProblem.CLASH, CospendProblem.PROJECT_GONE -> null
}

@Composable
private fun whatHappened(item: CospendAttention): String = when (item.problem) {
    CospendProblem.IN_BIN -> stringResource(R.string.cospend_problem_in_bin)
    CospendProblem.ERASED -> stringResource(R.string.cospend_problem_erased)
    CospendProblem.NOT_ALLOWED -> stringResource(R.string.cospend_problem_not_allowed)
    CospendProblem.STUCK -> stringResource(R.string.cospend_problem_stuck)
    CospendProblem.PROJECT_GONE -> pluralStringResource(R.plurals.cospend_problem_project_gone, item.count, item.count)
    CospendProblem.CLASH, CospendProblem.REFUSED ->
        item.reason?.let { stringResource(R.string.cospend_problem_refused_because, it) }
            ?: stringResource(R.string.cospend_problem_refused)
}

/** What [fields] say. On its own when there is only one; with several, each one after its name. */
@Composable
private fun CospendBill.text(fields: Set<CospendField>, project: CospendProject): String {
    val names = CospendField.entries.filter { it in fields }.map { field ->
        val value = when (field) {
            CospendField.WHAT -> billName(what)
            CospendField.COMMENT -> comment
            CospendField.AMOUNT -> moneyText(amount, project.currency)
            CospendField.PAYER -> memberName(project.member(payerId), project)
            CospendField.OWERS -> owerIds.distinct().map { memberName(project.member(it), project) }.joinToString(", ")
        }
        stringResource(field.label) to value
    }
    return names.singleOrNull()?.second ?: names.joinToString("\n") { (name, value) -> "$name: $value" }
}

private val CospendField.label: Int
    get() = when (this) {
        CospendField.WHAT -> R.string.cospend_what_was_it
        CospendField.COMMENT -> R.string.cospend_comment
        CospendField.AMOUNT -> R.string.cospend_amount
        CospendField.PAYER -> R.string.cospend_who_paid
        CospendField.OWERS -> R.string.cospend_for_whom
    }
