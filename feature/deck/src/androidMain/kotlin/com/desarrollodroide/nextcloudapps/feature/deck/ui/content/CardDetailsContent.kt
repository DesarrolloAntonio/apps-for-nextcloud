package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardLinkPreview
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.AttachmentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CommentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.DetailsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner

/**
 * Displays the card details with tabs.
 * This composable contains the tabs (Details, Attachments, Comments, Activity) and their content.
 *
 * @param card The card to display
 * @param availableLabels Available labels for the board
 * @param availableUsers Available users for the board
 * @param activities Card activities
 * @param isLoadingActivity Whether activities are being loaded
 * @param comments Card comments
 * @param isLoadingComments Whether comments are being loaded
 * @param attachments Card attachments
 * @param isLoadingAttachments Whether attachments are being loaded
 * @param serverUrl Server URL for loading attachments
 * @param authHeader Authentication header for loading attachments
 * @param description Current description state
 * @param onDescriptionChange Callback when description changes
 * @param onMarkAsDone Callback when mark as done is triggered
 * @param onArchiveCard Callback when archive card is triggered
 * @param onUnarchiveCard Callback when unarchive card is triggered
 * @param onToggleLabel Callback when a label is toggled
 * @param onAssignUser Callback when a user is assigned
 * @param onUnassignUser Callback when a user is unassigned
 * @param onDueDateChange Callback when due date changes
 * @param onAddAttachment Callback when add attachment is triggered
 * @param onDeleteAttachment Callback when an attachment is deleted
 * @param onAddComment Callback when a comment is added
 * @param onDeleteComment Callback when a comment is deleted
 * @param onLoadActivity Callback to load activities
 * @param onLoadComments Callback to load comments
 * @param onLoadAttachments Callback to load attachments
 */
@Composable
fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    activityLoadFailed: Boolean = false,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    commentsLoadFailed: Boolean = false,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    attachmentsLoadFailed: Boolean = false,
    serverUrl: String,
    authHeader: String,
    /** Who I am, so my comments show up as mine in the conversation. */
    currentUserId: String? = null,
    description: String,
    onDescriptionChange: (String) -> Unit,
    /** The board is shared without permission to edit: comments are still allowed. */
    readOnly: Boolean = false,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDueDateChange: (String?) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onColorChange: (String?) -> Unit,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    /** Returns whether it was saved, or is waiting to be uploaded: if not, the text stays in the box. */
    onAddComment: suspend (message: String, parentId: Int?) -> Boolean,
    onDeleteComment: (Int) -> Unit,
    onLoadActivity: () -> Unit,
    onLoadComments: () -> Unit,
    onLoadAttachments: () -> Unit,
    /** Paste an image from the clipboard. Null = not offered. */
    onPasteImage: (() -> Unit)? = null,
    canPasteImage: Boolean = false,
    isUploadingAttachment: Boolean = false,
    /**
     * The card header. It comes in as a slot and is NOT drawn up here directly: it is passed to the active tab so
     * that it draws it inside ITS scroll. Placed outside it would stay fixed, and on a phone the tab content would
     * only have a small window at the bottom.
     */
    hero: @Composable () -> Unit = {}
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(selectedTabIndex) {
        when (selectedTabIndex) {
            1 -> onLoadAttachments()
            2 -> onLoadComments()
            3 -> onLoadActivity()
        }
    }

    // What is half-written lives here and not in its tab, which leaves the screen when another one is opened.
    val scope = rememberCoroutineScope()
    var commentDraft by rememberSaveable { mutableStateOf("") }
    var descriptionDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var askToDiscard by rememberSaveable { mutableStateOf(false) }
    val hasUnsavedDescription = descriptionDraft != null && descriptionDraft != description

    BackHandler(enabled = hasUnsavedDescription) { askToDiscard = true }

    if (askToDiscard) {
        AlertDialog(
            onDismissRequest = { askToDiscard = false },
            title = { Text(stringResource(R.string.deck_discard_changes)) },
            text = { Text(stringResource(R.string.deck_the_description_has_changes_that_havent)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        descriptionDraft = null
                        askToDiscard = false
                    }
                ) { Text(stringResource(R.string.deck_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { askToDiscard = false }) { Text(stringResource(R.string.deck_keep_editing)) }
            }
        )
    }

    // One scroll per tab, alive while the card is open: when switching tabs and coming back, each one stays where it
    // was. Another card starts from the top.
    val detailsScroll = remember(card.id) { androidx.compose.foundation.ScrollState(0) }
    val filesList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }
    val commentsList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }
    val activityList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }

    // Everything above the tab content. The tab takes it inside its own scroll, so the whole page
    // scrolls and the header goes up.
    val header: @Composable () -> Unit = {
        Column {
            hero()

            // Modified and Created info
            Text(
            text = stringResource(
                R.string.deck_modified_created,
                DateUtils.formatTimestamp(card.lastModified),
                DateUtils.formatTimestamp(card.createdAt)
            ),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // Link preview, if the card came from one. It goes here, between the dates line and the tabs,
        // which is where the web puts it.
        CardLinkPreview(card = card, authHeader = authHeader)

        // The main action goes ABOVE the tabs, not inside one of them: marking a card as done is not one more detail
        // of the Details tab, it is what people come to do.
        if (!card.archived && !readOnly) {
            MarkAsDoneButton(
                isDone = !card.done.isNullOrEmpty(),
                onMarkAsDone = onMarkAsDone,
                onArchive = onArchiveCard,
            )
        }

        // Each tab has a label and, if applicable, a counter: with bare icons you would have to guess which is which,
        // and open them to know how many attachments or comments there are.
        CardDetailTabs(
            selected = selectedTabIndex,
            attachmentCount = card.attachmentCount ?: attachments.size,
            commentCount = if (comments.isNotEmpty()) comments.size else card.commentsCount,
            onSelect = { selectedTabIndex = it }
        )

        }
    }

    when (selectedTabIndex) {
            0 -> DetailsTabContent(
                header = header,
                scrollState = detailsScroll,
                card = card,
                availableLabels = availableLabels,
                availableUsers = availableUsers,
                description = description,
                descriptionDraft = descriptionDraft,
                onDescriptionDraftChange = { descriptionDraft = it },
                onEditDescription = { descriptionDraft = description },
                onSaveDescription = {
                    descriptionDraft?.takeIf { it != description }?.let(onDescriptionChange)
                    descriptionDraft = null
                },
                onCancelDescription = {
                    if (hasUnsavedDescription) askToDiscard = true else descriptionDraft = null
                },
                onToggleTask = onDescriptionChange,
                readOnly = readOnly,
                onUnarchiveCard = onUnarchiveCard,
                onToggleLabel = onToggleLabel,
                onAssignUser = onAssignUser,
                onUnassignUser = onUnassignUser,
                onDueDateChange = onDueDateChange,
                onStartDateChange = onStartDateChange,
                onColorChange = onColorChange
            )
            1 -> AttachmentsTabContent(
                header = header,
                listState = filesList,
                attachments = attachments,
                isLoading = isLoadingAttachments,
                loadFailed = attachmentsLoadFailed,
                serverUrl = serverUrl,
                authHeader = authHeader,
                cardId = card.id,
                readOnly = readOnly,
                onAddAttachment = onAddAttachment,
                onDeleteAttachment = onDeleteAttachment,
                onPasteImage = onPasteImage,
                canPasteImage = canPasteImage,
                isUploading = isUploadingAttachment
            )
            2 -> CommentsTabContent(
                header = header,
                listState = commentsList,
                comments = comments,
                isLoading = isLoadingComments,
                loadFailed = commentsLoadFailed,
                currentUserId = currentUserId,
                draft = commentDraft,
                onDraftChange = { commentDraft = it },
                onAddComment = { message, parentId ->
                    commentDraft = ""
                    scope.launch {
                        val saved = onAddComment(message, parentId)
                        if (!saved && commentDraft.isEmpty()) commentDraft = message
                    }
                },
                onDeleteComment = onDeleteComment
            )
            3 -> ActivityTabContent(
                header = header,
                listState = activityList,
                activities = activities,
                isLoading = isLoadingActivity,
                loadFailed = activityLoadFailed
            )
        }
}

/** A tab of the card detail: icon, label and, if applicable, how many there are. */
private data class CardTab(
    val icon: ImageVector,
    val label: String,
    val count: Int? = null,
)

@Composable
private fun CardDetailTabs(
    selected: Int,
    attachmentCount: Int,
    commentCount: Int,
    onSelect: (Int) -> Unit,
) {
    val tabs = listOf(
        CardTab(Icons.AutoMirrored.Outlined.Article, stringResource(UiR.string.common_details)),
        CardTab(Icons.Outlined.AttachFile, stringResource(R.string.deck_files), attachmentCount.takeIf { it > 0 }),
        CardTab(
            Icons.AutoMirrored.Outlined.Comment,
            stringResource(R.string.deck_comments),
            commentCount.takeIf { it > 0 }
        ),
        CardTab(Icons.Outlined.Bolt, stringResource(R.string.deck_activity)),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { index, tab ->
            val on = index == selected
            // The pill widens when selected, which is the indicator: there is no underline.
            val pillWidth by animateDpAsState(
                targetValue = if (on) 62.dp else 48.dp,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "tabPill",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    // For the E2E tests. The name comes from the label, so renaming a tab changes it too.
                    .testTag("card_tab_${tab.label.lowercase()}")
                    .clickable { onSelect(index) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .width(pillWidth)
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (on) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(21.dp),
                            tint = if (on) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (tab.count != null) {
                        Text(
                            text = if (tab.count > 99) "99+" else tab.count.toString(),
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
                    text = tab.label,
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Split button of the main action: the action on the left and its menu on the right. The menu carries "Archive card",
 * which is what is usually done right after marking it done and would otherwise have to be looked for in the overflow
 * menu.
 */
@Composable
private fun MarkAsDoneButton(
    isDone: Boolean,
    onMarkAsDone: () -> Unit,
    onArchive: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val container = if (isDone) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val content = if (isDone) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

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
                .clickable(onClick = onMarkAsDone),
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
                    .size(width = 56.dp, height = 56.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp))
                    .background(container)
                    .clickable { menuOpen = true },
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
