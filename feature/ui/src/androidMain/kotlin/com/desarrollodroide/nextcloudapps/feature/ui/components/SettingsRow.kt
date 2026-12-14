package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Section header: a small clover-shaped icon and the label, both in `primary`.
 *
 * The colored container is what makes the header visually anchor the group below it instead of
 * floating above it.
 */
@Composable
fun SettingsSectionHeader(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(MorphingShape(ExpressiveShape.Clover, ExpressiveShape.Clover, 0f))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Text(
            text = label,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Container of a settings group: a single rounded surface with the rows inside and no gap between
 * them, instead of loose cards.
 *
 * `clip` is not decorative: rows paint their background edge to edge when pressed, and without
 * clipping that background would spill over the group's corners.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 32.dp)
            .clip(RoundedCornerShape(32.dp))
            // One step above the design's `surfaceContainerLow`: in the light terracotta palette that
            // tone blends with the background and the group would stop reading as a group.
            .background(MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

/**
 * A settings row: expressive-shaped icon, title, subtitle and whatever goes on the right (a
 * chevron, a switch, a label).
 *
 * The icon changes shape when pressed, like the Home tiles, and the whole row is tinted with
 * `surfaceContainerHigh` while the touch lasts; with both of those the row needs no ripple, which
 * looks worse on a clipped group.
 *
 * A null [onClick] leaves the row as pure information, with no highlight or focus — which is what
 * the account and the version are.
 */
@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /**
     * Identifiers for the E2E tests, which need to target the title and the subtitle **separately**
     * (`SettingsAccountE2ETest` compares user and server one by one). The tag of the whole row is
     * not enough: when the semantics are merged both texts end up in the same node.
     */
    titleTestTag: String? = null,
    subtitleTestTag: String? = null,
    /**
     * How many lines the subtitle allows. Two for the usual case; a real explanation — how a
     * folder unfolds, for example — needs more, and cutting it to two leaves it half-said.
     */
    subtitleMaxLines: Int = 2,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    onClick: (() -> Unit)? = null,
    /**
     * If the row IS a switch, its state. Then the whole row is announced as a *switch* with its
     * name and state, and the `Switch` in [trailing] has `onCheckedChange = null`. Otherwise there
     * would be two targets for the same action and the unnamed switch would be read by TalkBack as
     * a bare "switch, off".
     */
    toggled: Boolean? = null,
    danger: Boolean = false,
    showDivider: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "rowMorph",
    )
    val rowBackground by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 150),
        label = "rowBackground",
    )

    val iconContainer = if (danger) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val onIconContainer = if (danger) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null && toggled != null) {
                        Modifier.toggleable(
                            value = toggled,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Switch,
                            onValueChange = { onClick() },
                        )
                    } else if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .background(rowBackground)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MorphingShape(restShape, pressShape, morph))
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = onIconContainer,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp)
            ) {
                Text(
                    text = title,
                    modifier = if (titleTestTag != null) Modifier.testTag(titleTestTag) else Modifier,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = if (danger) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .then(
                                if (subtitleTestTag != null) Modifier.testTag(subtitleTestTag)
                                else Modifier
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (trailing != null) {
                Box(contentAlignment = Alignment.Center) { trailing() }
            }
        }

        if (showDivider) {
            // Indented to where the icon ends (18 + 48 + 16), so the line separates the texts and
            // does not cut the icon column in half.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 82.dp, end = 18.dp)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}
