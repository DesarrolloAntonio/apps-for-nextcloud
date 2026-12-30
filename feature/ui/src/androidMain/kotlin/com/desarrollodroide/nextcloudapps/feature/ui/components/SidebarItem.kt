package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * A row of the sidebar: a filter, a category, a tag… The selected one is filled with `primaryContainer`.
 *
 * @param position where it falls in its group, which draws the rows as a single block (see [connectedListItemShape]).
 * @param count null, no number. A 0 is drawn: whoever does not want it passes null.
 * @param trailing what goes at the end, after the count: the ⋮ of the row, for example.
 */
@Composable
fun SidebarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    position: ListGroupPosition,
    modifier: Modifier = Modifier,
    count: Int? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        shape = connectedListItemShape(position)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.onPrimaryContainer else colors.primary
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                modifier = Modifier.weight(1f)
            )

            if (count != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        colors.onPrimaryContainer.copy(alpha = 0.15f)
                    } else {
                        colors.primary.copy(alpha = 0.1f)
                    }
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.onPrimaryContainer else colors.primary
                    )
                }
                if (trailing != null) Spacer(modifier = Modifier.width(4.dp))
            }

            trailing?.invoke()
        }
    }
}
