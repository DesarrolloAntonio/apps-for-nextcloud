package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * A button of a top bar: the icon on a round `surfaceVariant` background, the same one on every screen.
 *
 * The description goes on the button and not on the icon, so that TalkBack and the tests find the name, the role and
 * the `testTag` in the same node.
 *
 * @param modifier it goes on the outermost element: the button, or the box that holds the badge when there is one.
 * @param count if greater than 0, a badge with the number is drawn.
 */
@Composable
fun TopBarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int = 0,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val button: @Composable (Modifier) -> Unit = { buttonModifier ->
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = contentColor
            ),
            modifier = buttonModifier
                // All of its 48dp are the button's. Over something that can be tapped, like a map or a photo, what is
                // beyond the circle would go to that.
                .pointerInput(Unit) {}
                .semantics { this.contentDescription = contentDescription }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    }

    if (count > 0) {
        BadgedBox(badge = { Badge { Text(count.toString()) } }, modifier = modifier) { button(Modifier) }
    } else {
        button(modifier)
    }
}
