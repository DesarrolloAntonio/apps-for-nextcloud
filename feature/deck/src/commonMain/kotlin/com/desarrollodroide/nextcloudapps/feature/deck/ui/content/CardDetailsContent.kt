package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
 * Reusable content for displaying card details with tabs.
 * This composable contains the tabs (Details, Attachments, Comments, Activity) and their content.
 * It can be used in both the full CardDetailsScreen and the adaptive layout's detail pane.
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
 * @param boardId Board ID for attachment loading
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
 * @param initialTabIndex Initial tab to show (default 0 = Details)
 */
@Composable
fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    serverUrl: String,
    authHeader: String,
    boardId: Int,
    description: String,
    onDescriptionChange: (String) -> Unit,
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
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit,
    onLoadActivity: () -> Unit,
    onLoadComments: () -> Unit,
    onLoadAttachments: () -> Unit,
    initialTabIndex: Int = 0,
    /** AND-744: pegar imagen del portapapeles. Null en las plataformas que no lo traen. */
    onPasteImage: (() -> Unit)? = null,
    canPasteImage: Boolean = false,
    isUploadingAttachment: Boolean = false
) {
    var selectedTabIndex by remember { mutableStateOf(initialTabIndex) }
    var localDescription by remember(description) { mutableStateOf(description) }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Modified and Created info
        Text(
            text = "Modified ${DateUtils.formatTimestamp(card.lastModified)} · Created ${DateUtils.formatTimestamp(card.createdAt)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // Vista previa del enlace, si la tarjeta salió de uno. Va aquí, entre la línea de fechas y
        // las pestañas, que es donde la pone la web.
        CardLinkPreview(card = card, authHeader = authHeader)

        // Tab Row with icons only
        TabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Tab(
                selected = selectedTabIndex == 0,
                onClick = { selectedTabIndex = 0 },
                icon = {
                    Icon(
                        Icons.Outlined.Home,
                        contentDescription = "Details",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
            Tab(
                selected = selectedTabIndex == 1,
                onClick = {
                    selectedTabIndex = 1
                    onLoadAttachments()
                },
                icon = {
                    Icon(
                        Icons.Outlined.AttachFile,
                        contentDescription = "Attachments",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
            Tab(
                selected = selectedTabIndex == 2,
                onClick = {
                    selectedTabIndex = 2
                    onLoadComments()
                },
                icon = {
                    Icon(
                        Icons.AutoMirrored.Outlined.Comment,
                        contentDescription = "Comments",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
            Tab(
                selected = selectedTabIndex == 3,
                onClick = {
                    selectedTabIndex = 3
                    onLoadActivity()
                },
                icon = {
                    Icon(
                        Icons.Outlined.Bolt,
                        contentDescription = "Activity",
                        modifier = Modifier.size(22.dp)
                    )
                }
            )
        }

        // Tab Content
        when (selectedTabIndex) {
            0 -> DetailsTabContent(
                card = card,
                availableLabels = availableLabels,
                availableUsers = availableUsers,
                description = localDescription,
                onDescriptionChange = {
                    localDescription = it
                    onDescriptionChange(it)
                },
                onMarkAsDone = onMarkAsDone,
                onArchiveCard = onArchiveCard,
                onUnarchiveCard = onUnarchiveCard,
                onToggleLabel = onToggleLabel,
                onAssignUser = onAssignUser,
                onUnassignUser = onUnassignUser,
                onDueDateChange = onDueDateChange,
                onStartDateChange = onStartDateChange,
                onColorChange = onColorChange
            )
            1 -> AttachmentsTabContent(
                attachments = attachments,
                isLoading = isLoadingAttachments,
                serverUrl = serverUrl,
                authHeader = authHeader,
                boardId = boardId,
                cardId = card.id,
                stackId = card.stackId,
                onAddAttachment = onAddAttachment,
                onDeleteAttachment = onDeleteAttachment,
                onPasteImage = onPasteImage,
                canPasteImage = canPasteImage,
                isUploading = isUploadingAttachment
            )
            2 -> CommentsTabContent(
                comments = comments,
                isLoading = isLoadingComments,
                onAddComment = onAddComment,
                onDeleteComment = onDeleteComment
            )
            3 -> ActivityTabContent(
                activities = activities,
                isLoading = isLoadingActivity
            )
        }
    }
}
