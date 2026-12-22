package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.History
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Activity

@Composable
fun ActivityTabContent(
    /**
     * What goes ABOVE the tab content (header, main action and the tabs themselves), drawn INSIDE
     * this tab's scroll.
     *
     * This is deliberate: if the header lives outside, it stays pinned and only the part below
     * scrolls, which on a phone is a small window. Drawn in here, the whole page scrolls and the
     * header moves up with it. Each tab has its own scroll, so each one has to draw it.
     */
    header: @Composable () -> Unit = {},
    /**
     * The tab's scroll state, hoisted: each tab keeps its position when you switch to another
     * and back.
     */
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    activities: List<Activity>,
    isLoading: Boolean,
    /** Loading failed; an empty list does not mean "there is none". */
    loadFailed: Boolean = false
) {
    // A single list with the header first. The states (loading, no activity) go inside it rather than in an early
    // `return`, which would leave the screen without header, tabs and back arrow.
    LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
        item { header() }

        when {
            isLoading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            activities.isEmpty() -> item { EmptyActivityState(loadFailed) }
            else -> {
                item {
                    Text(
                        text = stringResource(R.string.deck_recent_activity),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                    )
                }

                itemsIndexed(
                    items = activities,
                    key = { _, activity -> activity.activityId }
                ) { index, activity ->
                    ActivityItem(
                        activity = activity,
                        isLast = index == activities.lastIndex,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .animateItem()
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyActivityState(loadFailed: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        if (loadFailed) R.string.deck_couldnt_load_activity else R.string.deck_no_activity_yet
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(
                        if (loadFailed) {
                            R.string.deck_check_your_connection_and_open_this_tab
                        } else {
                            R.string.deck_board_activity_will_appear_here
                        }
                    ),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * One timeline entry: the clover shape with the icon of what happened, the line joining it to the next one, and
 * beside it what was done and when.
 *
 * The icon comes from the sentence text, not from a server field: the API sends `icon` as a URL and `type` as plain
 * "deck", so neither tells a comment from a move.
 */
@Composable
private fun ActivityItem(
    activity: Activity,
    isLast: Boolean,
    modifier: Modifier = Modifier
) {
    val whenText = remember(activity.datetime) { DateUtils.formatRelativeTime(activity.datetime) }?.asString().orEmpty()
    val icon = remember(activity.subject) { activityIcon(activity.subject) }

    // `IntrinsicSize.Min` so the left column knows the height of the text on the right: without it
    // the `weight(1f)` of the line is zero (there is no height to share) and the timeline
    // collapses into a row of loose icons.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(ExpressiveShape.Clover.asShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .width(2.dp)
                        .weight(1f)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, top = 6.dp, bottom = if (isLast) 0.dp else 20.dp)
        ) {
            // The server sentence already names who did it ("You have…", "<user> has…"), so a separate
            // user line is redundant. So is the card name: we are INSIDE the card.
            Text(
                text = remember(activity.subject) { trimCardContext(activity.subject) },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (whenText.isNotBlank()) {
                Text(
                    text = whenText,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Removes the trailing "… in list X on board Y" from the sentence.
 *
 * The server sends the activity written for a global feed, where the board has to be named. Here we are already
 * INSIDE the card, and every entry would repeat the same suffix and take up more lines.
 */
private fun trimCardContext(subject: String): String =
    subject
        .replace(Regex("\\s+in list .+? on board .+$"), "")
        .replace(Regex("\\s+on board .+$"), "")
        .trim()

/** Which icon an activity gets, deduced from its own sentence. */
private fun activityIcon(subject: String): ImageVector {
    val s = subject.lowercase()
    return when {
        "comment" in s -> Icons.Outlined.ChatBubbleOutline
        "attachment" in s || "file" in s -> Icons.Outlined.AttachFile
        "due date" in s -> Icons.Outlined.Event
        "label" in s -> Icons.AutoMirrored.Outlined.Label
        "description" in s -> Icons.AutoMirrored.Outlined.Notes
        "done" in s -> Icons.Outlined.Check
        "moved" in s -> Icons.AutoMirrored.Outlined.DriveFileMove
        "created" in s -> Icons.Outlined.Add
        "renamed" in s || "title" in s -> Icons.Outlined.Edit
        "archiv" in s -> Icons.Outlined.Archive
        "assign" in s -> Icons.Outlined.Group
        else -> Icons.Outlined.Bolt
    }
}
