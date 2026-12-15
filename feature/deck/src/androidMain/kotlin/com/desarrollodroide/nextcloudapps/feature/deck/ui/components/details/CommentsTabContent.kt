package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils as DeckDateUtils
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.deck.Comment

@Composable
fun CommentsTabContent(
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
    comments: List<Comment>,
    isLoading: Boolean,
    /** Loading failed; an empty list does not mean "there is none". */
    loadFailed: Boolean = false,
    /** Who I am, to know which bubbles go on the right. Without it, all go on the left. */
    currentUserId: String? = null,
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit
) {
    var commentText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<Comment?>(null) }
    var commentToDelete by remember { mutableStateOf<Comment?>(null) }

    // Delete confirmation dialog
    commentToDelete?.let { comment ->
        AlertDialog(
            onDismissRequest = { commentToDelete = null },
            title = { Text("Delete comment") },
            text = { Text("Are you sure you want to delete this comment?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteComment(comment.id)
                        commentToDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { commentToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // A single list: the header is the first item, and the input box and the states (loading,
    // no comments) go inside it. The header used to be drawn only in the branch with comments,
    // so a card without any had no header or tabs.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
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
            comments.isEmpty() -> item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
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
                        text = if (loadFailed) "Couldn't load comments. Check your connection and open this tab again." else "No comments yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
            else -> items(comments) { comment ->
                CommentItem(
                    comment = comment,
                    isMine = currentUserId != null && comment.actorId == currentUserId,
                    onReply = { replyingTo = comment },
                    onDelete = { commentToDelete = comment },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // The input box goes at the END, below the conversation, as in any chat: on top it separated
        // the header from the comments and forced reading backwards.
        item {
            // No avatar of the user themselves: in a one-line composer it took space to remind you who
            // you are, which is the one thing you already know.
            Column(modifier = Modifier.padding(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Reply indicator
                        replyingTo?.let { reply ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reply.actorDisplayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = reply.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { replyingTo = null },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Cancel reply",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // The box is a pill: 56dp high, fully rounded, with the send button FILLED at the end.
                        // It used to be an `OutlinedTextField` inside a `Surface` with an 8dp corner and the avatar
                        // beside it: three boxes for a one-line field, and send as a loose icon that did not look
                        // like a button.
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
                                if (commentText.isEmpty()) {
                                    Text(
                                        text = if (replyingTo != null) {
                                            "Write a reply..."
                                        } else {
                                            "Write a comment..."
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = commentText,
                                    onValueChange = { commentText = it },
                                    // With its own tag: this screen has TWO text fields (the card title in the
                                    // header is the other) and a test looking for "the first EditText" ends up
                                    // typing the comment into the title.
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("card_comment_input")
                                        // The field had no accessibility name (UiAutomator flags it NAF and TalkBack
                                        // says only "edit box"): the hint text next to it did not reach the tree.
                                        .semantics {
                                            contentDescription = if (replyingTo != null) {
                                                "Write a reply"
                                            } else {
                                                "Write a comment"
                                            }
                                        },
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    maxLines = 4
                                )
                            }

                            val canSend = commentText.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(44.dp)
                                    .clip(ExpressiveShape.Squircle.asShape())
                                    .background(
                                        if (canSend) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        }
                                    )
                                    .clickable(enabled = canSend) {
                                        onAddComment(commentText, replyingTo?.id)
                                        commentText = ""
                                        replyingTo = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Send",
                                    modifier = Modifier.size(20.dp),
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                            }
                        }
                    }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * A comment, as a **conversation bubble**.
 *
 * A flat row (avatar, name, time and the text below, all equal and all on the left) is a list
 * of minutes, not a conversation: on a shared card you cannot tell at a glance who said what
 * or which one is yours. Mine go on the right in `primaryContainer`; the others on the left.
 * The corner pointing to the avatar stays small, which is what makes the bubble "come out"
 * of whoever is speaking.
 */
@Composable
private fun CommentItem(
    comment: Comment,
    isMine: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val corner = 28.dp
    val tip = 8.dp
    val shape = if (isMine) {
        RoundedCornerShape(corner, tip, corner, corner)
    } else {
        RoundedCornerShape(tip, corner, corner, corner)
    }
    val backgroundColor = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isMine) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        if (!isMine) CommentAvatar(comment)

        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .weight(1f, fill = false)
                .clip(shape)
                .background(backgroundColor)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.actorDisplayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = formatRelativeTime(comment.creationDateTime),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.65f),
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onReply, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                        contentDescription = "Reply",
                        modifier = Modifier.size(17.dp),
                        tint = contentColor.copy(alpha = 0.7f),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete",
                        modifier = Modifier.size(17.dp),
                        tint = contentColor.copy(alpha = 0.7f),
                    )
                }
            }

            comment.replyTo?.let { parentComment ->
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(contentColor.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(contentColor.copy(alpha = 0.5f))
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = parentComment.actorDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = contentColor.copy(alpha = 0.8f),
                        )
                        Text(
                            text = parentComment.message,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = contentColor.copy(alpha = 0.7f),
                        )
                    }
                }
            }

            Text(
                text = comment.message,
                modifier = Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
            )
        }

        if (isMine) CommentAvatar(comment)
    }
}

/** The initial of the speaker, in the cookie shape. */
@Composable
private fun CommentAvatar(comment: Comment) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(ExpressiveShape.Cookie.asShape())
            .background(getAvatarColor(comment.actorId)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = getInitials(comment.actorDisplayName),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun getInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "${parts[0].take(1)}${parts.last().take(1)}".uppercase()
    }
}

/**
 * The colour comes from `userColorHex` (`core/model`), the one used by the rest of the screens
 * and by iOS, so the same person has the same colour in comments, cards and the filter.
 */
private fun getAvatarColor(actorId: String): Color =
    Color(("FF" + userColorHex(actorId)).toLong(16))

/**
 * The comment time, in the device's time zone.
 *
 * The server sends UTC, so the offset must not be dropped: a comment written at 07:48 in Madrid
 * would show as 05:48, two hours in the past.
 */
/**
 * "2 h ago", not "2026-09-09 09:04".
 *
 * In a conversation the exact time says nothing; what you want to know is whether it is from a
 * moment ago or from last week.
 */
private fun formatRelativeTime(isoDateTime: String): String =
    DeckDateUtils.formatRelativeTime(isoDateTime)
