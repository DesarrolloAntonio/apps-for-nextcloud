package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The air at each side of a tab. */
private val TAB_MARGIN = 16.dp

/** The same where there is little room: with the icon it is as wide as a finger needs, and no less. */
private val NARROW_TAB_MARGIN = 12.dp

private val TAB_ICON_WIDTH = 24.dp

private val TAB_VERTICAL_MARGIN = 8.dp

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
 * width of a phone. In a narrow one the tabs are closer to each other, then the labels get a little smaller, and at last
 * there are only icons. It is the same for all of them: see [tabsLook].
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
        val look = tabsLook(tabs.map { it.label }, room = maxWidth - AROUND_WIDTH - fabWidth)
        val content: @Composable RowScope.() -> Unit = {
            tabs.forEach { FloatingTabButton(it, look) }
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
private fun FloatingTabButton(tab: FloatingTab, look: TabsLook) {
    ToggleButton(
        checked = tab.selected,
        onCheckedChange = { isChecked -> if (isChecked) tab.onClick() },
        modifier = Modifier.optionalTestTag(tab.testTag),
        shapes = ToggleButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = CircleShape,
            checkedShape = CircleShape
        ),
        contentPadding = PaddingValues(horizontal = look.margin, vertical = TAB_VERTICAL_MARGIN)
    ) {
        Icon(imageVector = tab.icon, contentDescription = tab.label)
        val shown by animateFloatAsState(
            targetValue = if (tab.selected && look.label != null) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
        )
        if (shown > 0f) {
            Text(
                text = tab.label,
                style = look.label ?: LocalTextStyle.current,
                modifier = Modifier
                    .clipToBounds()
                    .widthShown { shown }
                    .padding(start = ButtonDefaults.IconSpacing),
                maxLines = 1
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

/** How the tabs of a bar are drawn: all of them the same, or one would show its name when it is touched and another not. */
private class TabsLook(
    /** The air at each side of the icon. */
    val margin: Dp,
    /** Null if the labels do not fit: then the icons go alone. */
    val label: TextStyle?
)

/** The look with which the tabs and the longest of their [labels] fit in [room]. */
@Composable
private fun tabsLook(labels: List<String>, room: Dp): TabsLook {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, room, style, measurer, density) {
        with(density) {
            val longest = labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
            // How much of the longest label fits: with 1 or more, all of it.
            fun fit(margin: Dp): Float {
                val tabs = (TAB_ICON_WIDTH + margin * 2) * labels.size
                return ((room - tabs - ButtonDefaults.IconSpacing).toPx() - 1) / longest
            }

            val narrow = fit(NARROW_TAB_MARGIN)
            when {
                fit(TAB_MARGIN) >= 1 -> TabsLook(TAB_MARGIN, style)
                narrow >= 1 -> TabsLook(NARROW_TAB_MARGIN, style)
                // With a big font of the system it may get smaller: it is still as big as the normal one.
                narrow >= SMALLEST_FIT / fontScale -> TabsLook(NARROW_TAB_MARGIN, style.scaled(narrow, this))
                else -> TabsLook(NARROW_TAB_MARGIN, label = null)
            }
        }
    }
}

private fun TextStyle.scaled(by: Float, density: Density): TextStyle {
    fun TextUnit.scaled() = if (isSp) with(density) { (toPx() * by).toSp() } else this
    return copy(fontSize = fontSize.scaled(), letterSpacing = letterSpacing.scaled(), lineHeight = lineHeight.scaled())
}
