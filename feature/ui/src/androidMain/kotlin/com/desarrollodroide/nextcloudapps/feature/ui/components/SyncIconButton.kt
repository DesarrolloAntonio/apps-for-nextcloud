package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The sync button, with the wheel **spinning** while it syncs.
 *
 * Without the animation the button looks like it does nothing when tapped: the user taps and,
 * while the request goes and comes back, the screen stays exactly the same.
 *
 * It is also disabled while syncing: without that, tapping twice would launch two syncs.
 *
 * @param count if greater than 0, a badge with the number of pending changes is drawn.
 */
@Composable
fun SyncIconButton(
    isSyncing: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    count: Int = 0
) {
    val transition = rememberInfiniteTransition(label = "sync")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync-rotation"
    )

    val button: @Composable () -> Unit = {
        FilledIconButton(
            onClick = onClick,
            enabled = !isSyncing,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = modifier
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                // Counterclockwise: the Material icon already "points" that way and spinning the
                // other way looks like it is running backwards.
                modifier = Modifier.rotate(if (isSyncing) -angle else 0f)
            )
        }
    }

    if (count > 0) {
        BadgedBox(badge = { Badge { Text(count.toString()) } }) { button() }
    } else {
        button()
    }
}
