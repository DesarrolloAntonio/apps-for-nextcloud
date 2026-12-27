package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow

/**
 * One of the tabs of [FloatingTabs].
 *
 * @param label the name of the tab: it is read as the description of the icon, and drawn only while it is selected.
 * @param onClick it is not called when the tab is already the selected one.
 */
data class FloatingTab(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val testTag: String? = null
)

/**
 * A floating bar of mutually exclusive tabs, for the bottom of a screen.
 *
 * Only the SELECTED tab shows its label, which expands horizontally: that way several tabs and the [actions] fit in the
 * width of a phone.
 *
 * It uses the native [HorizontalFloatingToolbar], which brings its own pill container: a blurred bar behind it would
 * paint the background twice.
 *
 * @param modifier it goes on a box around the bar, which centers it. The bar itself cannot be stretched: with a FAB it
 *   measures its width minus the FAB, and a forced full width makes that subtraction negative and crashes.
 * @param floatingActionButton drawn next to the bar, in its own slot.
 *   `FloatingToolbarDefaults.StandardFloatingActionButton` is the one that fits it.
 * @param actions what goes after the tabs, inside the bar.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingTabs(
    tabs: List<FloatingTab>,
    modifier: Modifier = Modifier,
    floatingActionButton: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val content: @Composable RowScope.() -> Unit = {
        tabs.forEach { FloatingTabButton(it) }
        actions()
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (floatingActionButton != null) {
            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = floatingActionButton,
                content = content
            )
        } else {
            HorizontalFloatingToolbar(expanded = true, content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingTabButton(tab: FloatingTab) {
    ToggleButton(
        checked = tab.selected,
        onCheckedChange = { isChecked -> if (isChecked) tab.onClick() },
        modifier = Modifier.optionalTestTag(tab.testTag),
        shapes = ToggleButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = CircleShape,
            checkedShape = CircleShape
        )
    ) {
        Icon(imageVector = tab.icon, contentDescription = tab.label)
        AnimatedVisibility(
            visible = tab.selected,
            enter = expandHorizontally(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
            exit = shrinkHorizontally(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
        ) {
            Text(
                text = tab.label,
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
