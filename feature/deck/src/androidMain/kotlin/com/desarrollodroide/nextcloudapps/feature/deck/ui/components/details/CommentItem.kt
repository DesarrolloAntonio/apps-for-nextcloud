package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.UserAvatar
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
internal fun CommentItem(
    comment: Comment,
    isMine: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (isMine) colors.onPrimaryContainer else colors.onSurface
    val corner = 28.dp
    val tip = 8.dp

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
                .clip(
                    RoundedCornerShape(
                        topStart = if (isMine) corner else tip,
                        topEnd = if (isMine) tip else corner,
                        bottomEnd = corner,
                        bottomStart = corner
                    )
                )
                .background(if (isMine) colors.primaryContainer else colors.surfaceContainerLow)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            CommentHeader(comment, contentColor, onReply, onDelete)
            comment.replyTo?.let { QuotedComment(it, contentColor) }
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

@Composable
private fun CommentHeader(comment: Comment, color: Color, onReply: () -> Unit, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = comment.actorDisplayName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        // "2 h ago" and not the exact time, which says nothing in a conversation: what you want to know is whether it
        // is from a moment ago or from last week.
        Text(
            text = DateUtils.formatRelativeTime(comment.creationDateTime)?.asString().orEmpty(),
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = 0.65f),
        )
        Spacer(modifier = Modifier.weight(1f))
        SmallButton(Icons.AutoMirrored.Outlined.Reply, stringResource(R.string.deck_reply), color, onReply)
        SmallButton(Icons.Outlined.Delete, stringResource(UiR.string.common_delete), color, onDelete)
    }
}

@Composable
private fun SmallButton(icon: ImageVector, description: String, color: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(17.dp),
            tint = color.copy(alpha = 0.7f),
        )
    }
}

/** The one that is being answered, over the answer. */
@Composable
private fun QuotedComment(comment: Comment, color: Color) {
    Row(
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(color.copy(alpha = 0.5f))
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = comment.actorDisplayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = color.copy(alpha = 0.8f),
            )
            Text(
                text = comment.message,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = color.copy(alpha = 0.7f),
            )
        }
    }
}

/** The speaker, in the cookie shape. */
@Composable
private fun CommentAvatar(comment: Comment) {
    UserAvatar(
        uid = comment.actorId,
        name = comment.actorDisplayName,
        size = 38.dp,
        fontSize = 14.sp,
        shape = ExpressiveShape.Cookie.asShape()
    )
}
