package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A tab without its label, with the air around its icon. */
private val TAB_WIDTH = 56.dp

/** The button next to the bar, with the gap between both. */
private val FAB_WIDTH = 64.dp

/** What the bar leaves free: its own edges and a margin to the ones of the screen. */
private val AROUND_WIDTH = 32.dp

/** How small a label may get, next to its size with the normal font of the system. */
private const val SMALLEST_FIT = 0.8f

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
 * width of a phone. If there is not enough room for it, it gets a little smaller, or only the icon is left.
 *
 * It uses the native [HorizontalFloatingToolbar], which brings its own pill container: a blurred bar behind it would
 * paint the background twice.
 *
 * @param modifier it goes on a box around the bar, which centers it. The bar itself cannot be stretched: with a FAB it
 *   measures its width minus the FAB, and a forced full width makes that subtraction negative and crashes.
 * @param floatingActionButton drawn next to the bar, in its own slot.
 *   `FloatingToolbarDefaults.StandardFloatingActionButton` is the one that fits it.
 * @param actions what goes after the tabs, inside the bar. Its width is not counted when the label is made to fit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FloatingTabs(
    tabs: List<FloatingTab>,
    modifier: Modifier = Modifier,
    floatingActionButton: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val fabWidth = if (floatingActionButton == null) 0.dp else FAB_WIDTH
        val labelRoom = maxWidth - AROUND_WIDTH - TAB_WIDTH * tabs.size - fabWidth
        val content: @Composable RowScope.() -> Unit = {
            tabs.forEach { FloatingTabButton(it, labelRoom) }
            actions()
        }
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
private fun FloatingTabButton(tab: FloatingTab, labelRoom: Dp) {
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
        val room = labelRoom - ButtonDefaults.IconSpacing
        val style = styleToFit(tab.label, room)
        val shown by animateFloatAsState(
            targetValue = if (tab.selected && style != null) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        )
        if (shown > 0f) {
            Text(
                text = tab.label,
                style = style ?: LocalTextStyle.current,
                modifier = Modifier
                    .clipToBounds()
                    .widthShown { shown }
                    .padding(start = ButtonDefaults.IconSpacing)
                    .widthIn(max = room),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Takes only [fraction] of its width, from the end. Not an `AnimatedVisibility`: the toolbar asks for the width its
 * content wants to have, and that one answers with all of it since the first moment. While a label gave way to another
 * the bar had room for both, it was wider than the screen, and it jumped back at the end.
 */
private fun Modifier.widthShown(fraction: () -> Float) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    // The spring goes a little too far before it stops.
    val width = (placeable.width * fraction().coerceIn(0f, 1f)).roundToInt()
    layout(width, placeable.height) { placeable.place(width - placeable.width, 0) }
}

/**
 * The style with which the label fits in [room]: with a big font, or in a narrow phone, the bar would not fit on the
 * screen. Null if it would have to be too small to be read: then the icon goes alone.
 */
@Composable
private fun styleToFit(label: String, room: Dp): TextStyle? {
    val style = LocalTextStyle.current
    val width = rememberTextMeasurer().measure(label, style, maxLines = 1).size.width
    val density = LocalDensity.current
    val fit = with(density) { (room.toPx() - 1) / width }
    if (fit >= 1) return style
    if (fit < SMALLEST_FIT / density.fontScale) return null
    fun TextUnit.fitted() = if (isSp) with(density) { (toPx() * fit).toSp() } else this
    return style.copy(
        fontSize = style.fontSize.fitted(),
        letterSpacing = style.letterSpacing.fitted(),
        lineHeight = style.lineHeight.fitted()
    )
}
