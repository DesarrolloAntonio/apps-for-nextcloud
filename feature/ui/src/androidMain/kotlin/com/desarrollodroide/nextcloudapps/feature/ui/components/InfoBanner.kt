package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * What failed, on top of the list and without covering what is stored, which is what the user still wants to read.
 *
 * @param onDismiss null, it cannot be closed: it stays while the reason does.
 * @param actionText the button to do something about it, "Retry" for example. It needs [onAction].
 */
@Composable
fun InfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.CloudOff,
    onDismiss: (() -> Unit)? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val color = MaterialTheme.colorScheme.onErrorContainer
    val shape = RoundedCornerShape(12.dp)
    // What it says is what one touches: with the action only on its word, most of the banner would do nothing.
    val hasAction = actionText != null && onAction != null
    val touch = if (hasAction) Modifier.clip(shape).clickable(onClick = onAction) else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(touch),
        shape = shape,
        color = MaterialTheme.colorScheme.errorContainer,
        tonalElevation = 3.dp
    ) {
        Row(
            // The close button brings its own margin and height; without it, the banner keeps both.
            modifier = Modifier
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = if (onDismiss != null) 0.dp else 12.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = color
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = color,
                modifier = Modifier.weight(1f)
            )
            if (hasAction) {
                TextButton(onClick = onAction) { Text(text = actionText, color = color) }
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_dismiss),
                        modifier = Modifier.size(18.dp),
                        tint = color
                    )
                }
            }
        }
    }
}
