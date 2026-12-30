package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Something a task has: only what has a value gets a line.
 *
 * @property onClick opens it somewhere else, as a page.
 * @property onEdit null if it cannot be changed.
 * @property menu what opens on it when it is edited.
 */
internal class TaskAttribute(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val isLate: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val onEdit: (() -> Unit)? = null,
    val menu: (@Composable () -> Unit)? = null
)

@Composable
internal fun TaskAttributes(
    attributes: List<TaskAttribute>,
    modifier: Modifier = Modifier,
    /** What the task does not have yet, to add it. */
    missing: (@Composable FlowRowScope.() -> Unit)? = null
) {
    val size = attributes.size + if (missing != null) 1 else 0
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = modifier) {
        attributes.forEachIndexed { index, attribute -> AttributeRow(attribute, groupShape(index, size)) }
        missing?.let {
            Surface(
                shape = groupShape(size - 1, size),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
                    // Without it they look like tags of the task.
                    Text(
                        text = stringResource(R.string.tasks_add_to_task),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() }
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = it)
                }
            }
        }
    }
}

@Composable
private fun AttributeRow(attribute: TaskAttribute, shape: Shape) {
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .then((attribute.onClick ?: attribute.onEdit)?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(42.dp).clip(ExpressiveShape.Cookie.asShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Icon(
                    imageVector = attribute.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = attribute.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = attribute.value,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        attribute.isLate -> MaterialTheme.colorScheme.error
                        attribute.onClick != null -> MaterialTheme.colorScheme.primary
                        else -> Color.Unspecified
                    }
                )
                attribute.menu?.invoke()
            }
            if (attribute.onEdit != null && attribute.onClick != null) {
                // The row opens it, so changing it needs a place of its own.
                IconButton(
                    onClick = attribute.onEdit,
                    // In line with the pencils that are only a drawing.
                    modifier = Modifier.offset(x = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(UiR.string.common_edit_item, attribute.label),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else if (attribute.onEdit != null) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(UiR.string.common_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp).size(20.dp)
                )
            }
        }
    }
}
