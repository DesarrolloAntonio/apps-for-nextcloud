package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.LocalDeckSession
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardCommentActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.NoCardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.TabItems
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.CommentDraft
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Comment

/**
 * The conversation about a card, and the box to take part in it.
 *
 * @param draft what is being written. It lives outside: changing tabs takes this one out of the screen.
 * @param header what goes above, inside the scroll of this tab.
 */
@Composable
fun CommentsTabContent(
    comments: TabItems<Comment>,
    draft: CommentDraft,
    actions: CardCommentActions,
    listState: LazyListState = rememberLazyListState(),
    header: @Composable () -> Unit = {}
) {
    // Its id and not the comment, so that turning the device does not take the question off the screen.
    var deletingId by rememberSaveable { mutableStateOf<Int?>(null) }
    val me = LocalDeckSession.current.userId

    // A single list: the header is the first item, and the input box and the states (loading, no comments) go inside
    // it. Otherwise a card without comments would have no header or tabs.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { header() }
        when {
            comments.showsSpinner -> item { TabSpinner() }
            comments.items.isEmpty() -> item { NoComments(comments.loadFailed) }
            else -> items(comments.items) { comment ->
                CommentItem(
                    comment = comment,
                    isMine = comment.actorId == me,
                    onReply = { actions.onDraftChange(draft.copy(replyingTo = comment.id)) },
                    onDelete = { deletingId = comment.id },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
        // The input box goes at the END, below the conversation, as in any chat.
        item {
            // No avatar of the user themselves: in a one-line composer it would take space to remind you who you are.
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                if (draft.replyingTo != null) {
                    ReplyingTo(
                        // Null for a moment after the screen is created again, until the comments arrive.
                        comment = comments.items.find { it.id == draft.replyingTo },
                        onCancel = { actions.onDraftChange(draft.copy(replyingTo = null)) }
                    )
                }
                CommentBox(
                    draft = draft,
                    onTextChange = { actions.onDraftChange(draft.copy(text = it)) },
                    onSend = actions.onSend
                )
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    deletingId?.let { id ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.deck_delete_comment),
            text = stringResource(R.string.deck_are_you_sure_you_want_to_delete_this),
            icon = null,
            onDismiss = { deletingId = null },
            onConfirm = {
                deletingId = null
                actions.onDelete(id)
            }
        )
    }
}

@Composable
private fun NoComments(loadFailed: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Comment,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(
                if (loadFailed) {
                    R.string.deck_couldnt_load_comments_check_your_connection
                } else {
                    R.string.deck_no_comments_yet
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

/** Over the box: which comment is being answered. */
@Composable
private fun ReplyingTo(comment: Comment?, onCancel: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Reply,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = comment?.actorDisplayName.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = comment?.message.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.deck_cancel_reply),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A pill with the send button FILLED at the end: as a loose icon it would not look like a button. */
@Composable
private fun CommentBox(draft: CommentDraft, onTextChange: (String) -> Unit, onSend: () -> Unit) {
    val isReply = draft.replyingTo != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (draft.text.isEmpty()) {
                Text(
                    text = stringResource(if (isReply) R.string.deck_write_a_reply else R.string.deck_write_a_comment),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val fieldName = stringResource(
                if (isReply) R.string.deck_write_a_reply_label else R.string.deck_write_a_comment_label
            )
            BasicTextField(
                value = draft.text,
                onValueChange = onTextChange,
                // With its own tag: this screen has TWO text fields (the card title in the header
                // is the other), and a test looking for "the first EditText" would type the
                // comment into the title.
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_comment_input")
                    // The hint text next to the field does not reach the accessibility tree:
                    // without this, TalkBack says only "edit box".
                    .semantics { contentDescription = fieldName },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                maxLines = 4
            )
        }
        SendButton(isEnabled = draft.text.isNotBlank(), onClick = onSend)
    }
}

@Composable
private fun SendButton(isEnabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .padding(start = 8.dp)
            .size(44.dp)
            .clip(ExpressiveShape.Squircle.asShape())
            .background(if (isEnabled) colors.primary else colors.surfaceContainerHighest)
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Send,
            contentDescription = stringResource(R.string.deck_send),
            modifier = Modifier.size(20.dp),
            tint = if (isEnabled) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun TabPreview(comments: TabItems<Comment>, draft: CommentDraft = CommentDraft()) {
    AppTheme { CommentsTabContent(comments, draft, NoCardActions.comments) }
}

@ThemePreviews
@Composable
private fun CommentsPreview() =
    TabPreview(TabItems(DeckPreviewData.comments), CommentDraft(text = "On my way", replyingTo = 1))

@ThemePreviews
@Composable
private fun CommentsEmptyPreview() = TabPreview(TabItems())

@ThemePreviews
@Composable
private fun CommentsNotLoadedPreview() = TabPreview(TabItems(loadFailed = true))
