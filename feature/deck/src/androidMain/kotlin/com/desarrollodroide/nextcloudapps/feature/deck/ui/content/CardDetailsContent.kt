package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.AttachmentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailHero
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailTab
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailTabs
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardLinkPreview
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CommentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.DescriptionEditing
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.DetailsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.MarkAsDoneButton
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.TabItems
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.CommentDraft
import com.desarrollodroide.nextcloudapps.feature.ui.components.DiscardChangesDialog
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner

/**
 * An open card.
 *
 * @param description the one of the [card] and, while it is being saved, the one that is on its way.
 * @param availableLabels the ones of its board.
 * @param availableUsers who it can be assigned to.
 * @param canEdit false if the board is shared without permission to edit: comments are still allowed.
 */
data class CardDetailsState(
    val card: Card,
    val description: String,
    val boardTitle: String?,
    val stackTitle: String?,
    val availableLabels: List<Label>,
    val availableUsers: List<Owner>,
    val canEdit: Boolean,
    val isSaving: Boolean,
    val files: TabItems<Attachment>,
    val isUploading: Boolean,
    val canPasteImage: Boolean,
    val comments: TabItems<Comment>,
    val commentDraft: CommentDraft,
    val activity: TabItems<Activity>
) {
    /** An archived card has to be brought back before changing it. */
    val isEditable: Boolean get() = canEdit && !card.archived
}

/** What can be done with an open card. */
data class CardActions(
    val onTitleChange: (Card, String) -> Unit,
    val onDescriptionChange: (Card, String) -> Unit,
    val onToggleDone: (Card) -> Unit,
    val onArchive: (Card) -> Unit,
    val onUnarchive: (Card) -> Unit,
    val onToggleLabel: (Card, Label) -> Unit,
    val onToggleAssignee: (Card, Owner) -> Unit,
    /** The dates go in ISO-8601. Null takes them away, and so does it with the color. */
    val onDueDateChange: (Card, String?) -> Unit,
    val onStartDateChange: (Card, String?) -> Unit,
    /** In hexadecimal, without the '#'. */
    val onColorChange: (Card, String?) -> Unit,
    val files: CardFileActions,
    val comments: CardCommentActions,
    /** The tab has been opened, and it has to be asked for. */
    val onOpenActivity: () -> Unit
)

/** What can be done with the files of a card. */
data class CardFileActions(
    val onOpen: () -> Unit,
    val onAdd: () -> Unit,
    /** The image that is in the clipboard. */
    val onPaste: () -> Unit,
    val onDelete: (Attachment) -> Unit
)

/** What can be done with the comments of a card. */
data class CardCommentActions(
    val onOpen: () -> Unit,
    val onDraftChange: (CommentDraft) -> Unit,
    /** The draft. */
    val onSend: () -> Unit,
    val onDelete: (Int) -> Unit
)

/** A card with its tabs: the details, the files, the comments and the activity. */
@Composable
fun CardDetailsContent(state: CardDetailsState, actions: CardActions, onBackClick: () -> Unit) {
    val card = state.card
    var tab by rememberSaveable { mutableStateOf(CardDetailTab.DETAILS) }
    // Reloaded every time the tab is opened, so what another device adds shows up without reopening the card.
    LaunchedEffect(tab) {
        when (tab) {
            CardDetailTab.DETAILS -> Unit
            CardDetailTab.FILES -> actions.files.onOpen()
            CardDetailTab.COMMENTS -> actions.comments.onOpen()
            CardDetailTab.ACTIVITY -> actions.onOpenActivity()
        }
    }
    val editing = rememberDescriptionEditing(state, actions)
    val scrolls = remember(card.id) { CardScrolls() }

    val header: @Composable () -> Unit = {
        CardHeader(
            state = state,
            actions = actions,
            tab = tab,
            onTabChange = { tab = it },
            // The same as the system Back: it asks first if the description is half-written.
            onBackClick = { if (editing.hasChanges) editing.onCancel() else onBackClick() }
        )
    }
    when (tab) {
        CardDetailTab.DETAILS -> DetailsTabContent(state, actions, editing, scrolls.details, header)
        CardDetailTab.FILES -> AttachmentsTabContent(state, actions.files, scrolls.files, header)
        CardDetailTab.COMMENTS -> CommentsTabContent(
            comments = state.comments,
            draft = state.commentDraft,
            actions = actions.comments,
            listState = scrolls.comments,
            header = header
        )
        CardDetailTab.ACTIVITY -> ActivityTabContent(state.activity, scrolls.activity, header)
    }
}

/**
 * One scroll per tab, alive while the card is open: when switching tabs and coming back, each one stays where it was.
 * Another card starts from the top.
 */
private class CardScrolls {
    val details = ScrollState(0)
    val files = LazyListState()
    val comments = LazyListState()
    val activity = LazyListState()
}

/**
 * What is half-written of the description. It lives here and not in its tab, which leaves the screen when another one
 * is opened. Going back with something written asks first.
 */
@Composable
private fun rememberDescriptionEditing(state: CardDetailsState, actions: CardActions): DescriptionEditing {
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    var asksToDiscard by rememberSaveable { mutableStateOf(false) }
    val hasChanges = draft != null && draft != state.description

    BackHandler(enabled = hasChanges) { asksToDiscard = true }
    if (asksToDiscard) {
        DiscardChangesDialog(
            text = stringResource(R.string.deck_the_description_has_changes_that_havent),
            onKeepEditing = { asksToDiscard = false },
            onDiscard = {
                draft = null
                asksToDiscard = false
            }
        )
    }

    return DescriptionEditing(
        draft = draft,
        hasChanges = hasChanges,
        onDraftChange = { draft = it },
        onEdit = { draft = state.description },
        onSave = {
            draft?.takeIf { it != state.description }?.let { actions.onDescriptionChange(state.card, it) }
            draft = null
        },
        onCancel = { if (hasChanges) asksToDiscard = true else draft = null }
    )
}

/**
 * Everything above the content of the tab. Each tab draws it INSIDE its own scroll: placed outside it would stay fixed,
 * and on a phone the content would only have a small window at the bottom.
 */
@Composable
private fun CardHeader(
    state: CardDetailsState,
    actions: CardActions,
    tab: CardDetailTab,
    onTabChange: (CardDetailTab) -> Unit,
    onBackClick: () -> Unit
) {
    val card = state.card
    Column {
        CardDetailHero(state, onTitleChange = { actions.onTitleChange(card, it) }, onBackClick = onBackClick)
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
        // Between the dates line and the tabs, which is where the web puts it.
        CardLinkPreview(card)
        // The main action goes ABOVE the tabs, not inside one of them: marking a card as done is not one more detail
        // of the Details tab, it is what people come to do.
        if (state.isEditable) {
            MarkAsDoneButton(
                isDone = card.isDone,
                onMarkAsDone = { actions.onToggleDone(card) },
                onArchive = { actions.onArchive(card) }
            )
        }
        CardDetailTabs(
            selected = tab,
            fileCount = card.attachmentCount ?: state.files.items.size,
            commentCount = state.comments.items.size.takeIf { it > 0 } ?: card.commentsCount,
            onSelect = onTabChange
        )
    }
}

/** For the previews of the card and of its tabs. */
internal val NoCardActions = CardActions(
    onTitleChange = { _, _ -> },
    onDescriptionChange = { _, _ -> },
    onToggleDone = {},
    onArchive = {},
    onUnarchive = {},
    onToggleLabel = { _, _ -> },
    onToggleAssignee = { _, _ -> },
    onDueDateChange = { _, _ -> },
    onStartDateChange = { _, _ -> },
    onColorChange = { _, _ -> },
    files = CardFileActions(onOpen = {}, onAdd = {}, onPaste = {}, onDelete = {}),
    comments = CardCommentActions(onOpen = {}, onDraftChange = {}, onSend = {}, onDelete = {}),
    onOpenActivity = {}
)

internal val previewCard = CardDetailsState(
    card = DeckPreviewData.sampleCard,
    description = "## To do\n- [x] Read the documentation\n- [ ] Write the code",
    boardTitle = DeckPreviewData.sampleBoard.title,
    stackTitle = DeckPreviewData.sampleStack.title,
    availableLabels = DeckPreviewData.sampleBoard.labels,
    availableUsers = DeckPreviewData.owners,
    canEdit = true,
    isSaving = false,
    files = TabItems(DeckPreviewData.attachments),
    isUploading = false,
    canPasteImage = true,
    comments = TabItems(DeckPreviewData.comments),
    commentDraft = CommentDraft(),
    activity = TabItems(DeckPreviewData.activities)
)
