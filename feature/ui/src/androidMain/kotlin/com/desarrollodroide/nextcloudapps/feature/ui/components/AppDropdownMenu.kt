package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A single style for the "three dots" (overflow) menus across the app.
 *
 * The design comes from Deck (`CardOptionsMenu` / `BoardDropdownMenu` /
 * `BoardDisplayOptionsMenu`), which was the only one with its own identity while
 * Notes, Bookmarks and News used the stock `DropdownMenu`. It lives here so it
 * does not diverge again: a 16.dp-radius container, 280.dp minimum width and
 * each action with its icon inside a chip tinted at 10 %.
 */
object AppMenuAccent {
    val Blue = Color(0xFF2196F3)
    val Green = Color(0xFF4CAF50)
    val Orange = Color(0xFFFF9800)
    val Red = Color(0xFFF44336)
    val Purple = Color(0xFF9C27B0)
    val Teal = Color(0xFF00897B)
    val Grey = Color(0xFF607D8B)
}

private val MenuCornerRadius = 16.dp
private val MenuMinWidth = 280.dp

/**
 * Menu container. Replaces `DropdownMenu` in the overflow menus.
 *
 * It wraps in its own `MaterialTheme` because the popup takes its shape from
 * `shapes.extraSmall`, which cannot be rounded with a `Modifier` alone.
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    minWidth: androidx.compose.ui.unit.Dp = MenuMinWidth,
    content: @Composable ColumnScope.() -> Unit
) {
    MaterialTheme(
        shapes = MaterialTheme.shapes.copy(
            extraSmall = RoundedCornerShape(MenuCornerRadius)
        )
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            offset = offset,
            modifier = modifier
                .widthIn(min = minWidth)
                // A `DropdownMenu` is drawn in its OWN `Popup`, and a Popup has its own composition
                // root: the `testTagsAsResourceId` property that `MainActivity` sets on the app's
                // Box **does not reach here**. Result: the entries' `testTag`s exist and are on
                // screen, yet UiAutomator finds none of them — every `By.res` fails at once, as if
                // the global property were missing. It is repeated here, which covers every menu in
                // the app.
                .exposeTestTags()
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(MenuCornerRadius)
                )
        ) {
            content()
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

/**
 * A menu action: 15.sp text + icon in a square colored chip.
 *
 * @param accent color of the icon; the chip uses the same color at 10 %.
 * @param isDestructive draws the text in `error` and sets it to medium weight.
 * @param badge small label on the right (e.g. "Permanent").
 * @param trailing control on the right (a `Switch` in the options menus).
 */
@Composable
fun AppDropdownMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AppMenuAccent.Grey,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    badge: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val resolvedAccent = if (isDestructive) MaterialTheme.colorScheme.error else accent
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = text,
                    fontSize = 15.sp,
                    color = if (isDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        Color.Unspecified
                    },
                    fontWeight = if (isDestructive) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (badge != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = badge,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(16.dp))
                    trailing()
                }
            }
        },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            AppMenuIcon(icon = icon, accent = resolvedAccent)
        },
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

/**
 * Item of a single-choice menu (sort by…): the chip carries a check and only shows on the
 * active option. When it is not active it reserves the space so the texts do not shift.
 */
@Composable
fun AppDropdownMenuSelectableItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Unspecified
                }
            )
        },
        onClick = onClick,
        leadingIcon = {
            if (selected) {
                AppMenuIcon(icon = Icons.Outlined.Check, accent = MaterialTheme.colorScheme.primary)
            } else {
                Spacer(modifier = Modifier.size(32.dp))
            }
        },
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

/** The icon chip, exposed for items that do not fit `AppDropdownMenuItem`. */
@Composable
fun AppMenuIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = accent
        )
    }
}

/** Separator between groups of actions. */
@Composable
fun AppDropdownMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )
}

/** Optional header: the name of what the menu acts on. */
@Composable
fun AppDropdownMenuHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)
    )
}
