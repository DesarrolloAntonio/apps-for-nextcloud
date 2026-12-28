package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownTitle
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem.Kind
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * What was written here and the server did not take. Nothing of it is thrown away without an answer.
 *
 * @param onSaveInList asks for the list first.
 */
@Composable
internal fun ProblemsSheet(
    problems: List<TaskProblem>,
    now: TaskDate,
    onAnswer: (taskId: Long, answer: TaskAnswer) -> Unit,
    onSaveInList: (taskId: Long) -> Unit,
    onDismiss: () -> Unit
) {
    TasksSheet(onDismiss, title = pluralStringResource(R.plurals.tasks_need_you, problems.size, problems.size)) {
        Text(
            text = stringResource(R.string.tasks_problems_why),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        for (problem in problems) {
            Problem(problem, now, { onAnswer(problem.task.id, it) }, { onSaveInList(problem.task.id) })
        }
    }
}

@Composable
private fun Problem(problem: TaskProblem, now: TaskDate, onAnswer: (TaskAnswer) -> Unit, onSaveInList: () -> Unit) {
    val isDisputed = problem.kind == Kind.CHANGED_ON_BOTH_SIDES
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth().testTag("tasks_problem_${problem.task.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val accent = (if (isDisputed) ExpressiveAccent.Sage else ExpressiveAccent.Rose).colors()
                val shape = if (isDisputed) ExpressiveShape.Clover else ExpressiveShape.Burst
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(shape.asShape()).background(accent.container)
                ) {
                    Icon(
                        imageVector = if (isDisputed) Icons.Outlined.Edit else Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = accent.onContainer,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column {
                    Text(
                        problem.task.shownTitle(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = problem.why(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isDisputed) {
                problem.serverTitle?.let { Versions(problem.task.title, it, problem.serverChangedAt, now) }
                problem.serverNotes?.let { Versions(problem.task.notes, it, problem.serverChangedAt, now) }
            }
            if (problem.kind == Kind.DELETED_ELSEWHERE) {
                Text(stringResource(R.string.tasks_problem_deleted_why), style = MaterialTheme.typography.bodyMedium)
            }
            Answers(problem, onAnswer, onSaveInList)
        }
    }
}

@Composable
private fun TaskProblem.why(): String = when (kind) {
    Kind.CHANGED_ON_BOTH_SIDES -> stringResource(
        when {
            serverNotes == null -> R.string.tasks_problem_title
            serverTitle == null -> R.string.tasks_problem_notes
            else -> R.string.tasks_problem_both
        }
    )
    Kind.DELETED_ELSEWHERE -> stringResource(R.string.tasks_problem_deleted)
    Kind.LIST_GONE -> stringResource(R.string.tasks_problem_list_gone)
    Kind.NOT_ALLOWED -> listName?.let { stringResource(R.string.tasks_problem_not_allowed, it) }
        ?: stringResource(R.string.tasks_problem_not_allowed_here)
    Kind.REFUSED -> stringResource(R.string.tasks_problem_refused)
}

/** The same thing as it is on each side. */
@Composable
private fun Versions(mine: String, server: String, serverChangedAt: TaskDate?, now: TaskDate) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        Version(stringResource(R.string.tasks_this_device), null, mine, isMine = true, Modifier.weight(1f))
        Version(
            stringResource(R.string.tasks_server), serverChangedAt?.fullText(now), server, isMine = false,
            Modifier.weight(1f)
        )
    }
}

@Composable
private fun Version(side: String, date: String?, text: String, isMine: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isMine) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (isMine) colors.onPrimaryContainer else colors.onSurface,
        modifier = modifier.fillMaxHeight()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
            Text(side, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            date?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            Text(
                text = text.ifBlank { stringResource(R.string.tasks_nothing_written) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 12,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The first one is the one that loses nothing. */
@Composable
private fun Answers(problem: TaskProblem, onAnswer: (TaskAnswer) -> Unit, onSaveInList: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (problem.kind) {
            Kind.CHANGED_ON_BOTH_SIDES -> {
                if (problem.serverNotes != null) {
                    Best(R.string.tasks_keep_both) { onAnswer(TaskAnswer.KeepBoth) }
                    Other(R.string.tasks_keep_mine) { onAnswer(TaskAnswer.KeepMine) }
                } else {
                    Best(R.string.tasks_keep_mine) { onAnswer(TaskAnswer.KeepMine) }
                }
                Other(R.string.tasks_keep_servers) { onAnswer(TaskAnswer.KeepServers) }
            }
            Kind.DELETED_ELSEWHERE -> {
                Best(R.string.tasks_create_again) { onAnswer(TaskAnswer.CreateAgain) }
                Other(R.string.tasks_discard) { onAnswer(TaskAnswer.Discard) }
            }
            Kind.LIST_GONE, Kind.NOT_ALLOWED -> {
                Best(R.string.tasks_save_in_list, onSaveInList)
                Other(R.string.tasks_discard) { onAnswer(TaskAnswer.Discard) }
            }
            Kind.REFUSED -> {
                Best(UiR.string.common_try_again) { onAnswer(TaskAnswer.TryAgain) }
                Other(R.string.tasks_discard) { onAnswer(TaskAnswer.Discard) }
            }
        }
    }
}

@Composable
private fun Best(text: Int, onClick: () -> Unit) = Button(onClick = onClick) { Text(stringResource(text)) }

@Composable
private fun Other(text: Int, onClick: () -> Unit) = OutlinedButton(onClick = onClick) { Text(stringResource(text)) }
