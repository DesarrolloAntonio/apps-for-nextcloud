package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Floating "create" button, bottom right. The Android twin of iOS's `AppFAB`.
 *
 * The create action used to be one more `FilledIconButton` inside the `TopAppBar`, where it was
 * confused with sync / filter / menu and was also in the hardest zone to reach with the thumb. On
 * Android the idiomatic choice is a FAB, so it is taken out of the bar. **Android only**: on iOS
 * the "+" stays at the top, which is idiomatic there.
 *
 * It goes in the `floatingActionButton` slot of the `Scaffold`, which already handles position and
 * insets. Mind what is below: the content must reserve space or the FAB covers the last list
 * item — pass `bottomPadding` to the content, not to the `Scaffold`.
 *
 * @param menu if given, the FAB opens this menu instead of invoking [onClick] — the case of News
 *   and Bookmarks, where "+" offers two things (feed/folder, bookmark/folder).
 */
@Composable
fun AppCreateFab(
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Add,
    onClick: () -> Unit = {},
    menu: @Composable ((expanded: Boolean, onDismiss: () -> Unit) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        FloatingActionButton(
            onClick = { if (menu != null) expanded = true else onClick() },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.semantics { this.contentDescription = contentDescription }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
        // The menu is anchored to the FAB's Box, so it unfolds from the corner and not from the top
        // bar.
        menu?.invoke(expanded) { expanded = false }
    }
}
