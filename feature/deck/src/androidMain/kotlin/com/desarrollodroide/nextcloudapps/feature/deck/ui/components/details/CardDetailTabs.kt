package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The tabs of a card, in the order they are drawn. Their names in the code are also the ones of the test tags. */
enum class CardDetailTab(@param:StringRes internal val label: Int, internal val icon: ImageVector) {
    DETAILS(UiR.string.common_details, Icons.AutoMirrored.Outlined.Article),
    FILES(R.string.deck_files, Icons.Outlined.AttachFile),
    COMMENTS(R.string.deck_comments, Icons.AutoMirrored.Outlined.Comment),
    ACTIVITY(R.string.deck_activity, Icons.Outlined.Bolt)
}

/**
 * Each tab has a label and, if applicable, a counter: with bare icons you would have to guess which is which, and open
 * them to know how many attachments or comments there are.
 */
@Composable
internal fun CardDetailTabs(
    selected: CardDetailTab,
    fileCount: Int,
    commentCount: Int,
    onSelect: (CardDetailTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CardDetailTab.entries.forEach { tab ->
            TabButton(
                tab = tab,
                count = when (tab) {
                    CardDetailTab.FILES -> fileCount
                    CardDetailTab.COMMENTS -> commentCount
                    else -> 0
                },
                isSelected = tab == selected,
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TabButton(
    tab: CardDetailTab,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag("card_tab_${tab.name.lowercase()}")
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            TabIcon(tab.icon, isSelected)
            if (count > 0) {
                Text(
                    text = if (count > 99) "99+" else count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onError,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-2).dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.error)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = stringResource(tab.label),
            modifier = Modifier.padding(top = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** The pill widens when selected, which is the indicator: there is no underline. */
@Composable
private fun TabIcon(icon: ImageVector, isSelected: Boolean) {
    val pillWidth by animateDpAsState(
        targetValue = if (isSelected) 62.dp else 48.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "tabPill",
    )
    Box(
        modifier = Modifier
            .width(pillWidth)
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            // The name is the text under it.
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = if (isSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/**
 * Split button of the main action: the action on the left and its menu on the right. The menu carries "Archive card",
 * which is what is usually done right after marking it done and would otherwise have to be looked for in the overflow
 * menu.
 */
@Composable
internal fun MarkAsDoneButton(isDone: Boolean, onMarkAsDone: () -> Unit, onArchive: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val container = if (isDone) colors.tertiaryContainer else colors.primary
    val content = if (isDone) colors.onTertiaryContainer else colors.onPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                .background(container)
                .clickable(role = Role.Button, onClick = onMarkAsDone),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isDone) Icons.Outlined.TaskAlt else Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = content,
            )
            Text(
                text = stringResource(if (isDone) R.string.deck_card_completed else R.string.deck_mark_as_done),
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp,
                color = content,
            )
        }
        Box {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp))
                    .background(container)
                    .clickable(role = Role.Button) { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.deck_more_actions),
                    tint = content,
                )
            }
            AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                AppDropdownMenuItem(
                    text = stringResource(R.string.deck_archive_card),
                    icon = Icons.Outlined.Archive,
                    onClick = {
                        menuOpen = false
                        onArchive()
                    }
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CardDetailTabsPreview() {
    AppTheme {
        Column {
            MarkAsDoneButton(isDone = false, onMarkAsDone = {}, onArchive = {})
            MarkAsDoneButton(isDone = true, onMarkAsDone = {}, onArchive = {})
            CardDetailTabs(CardDetailTab.FILES, fileCount = 3, commentCount = 120, onSelect = {})
        }
    }
}
