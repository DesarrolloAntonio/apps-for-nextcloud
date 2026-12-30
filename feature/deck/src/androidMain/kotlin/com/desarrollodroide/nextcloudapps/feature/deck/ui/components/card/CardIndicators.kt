package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.UserAvatar
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.avatarRing
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.checklistProgressOf

/** The green of what is finished: a card, or all the tasks of its description. */
internal val DoneColor = Color(0xFF4CAF50)

/** False if there would be nothing to draw. */
internal val Card.hasIndicators: Boolean
    get() = isDone || !labels.isNullOrEmpty() || hasDetailsToShow

/** The last row, which is not there in a compact card. */
private val Card.hasDetailsToShow: Boolean
    get() = (!isDone && duedate != null) ||
        (attachmentCount ?: 0) > 0 ||
        commentsCount > 0 ||
        !description.isNullOrBlank() ||
        !assignedUsers.isNullOrEmpty()

/** What a card says of itself under its title. A compact one, only when it was done and the colors of its labels. */
@Composable
fun CardIndicators(card: Card, isCompact: Boolean, modifier: Modifier = Modifier) {
    val labels = card.labels.orEmpty()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
    ) {
        if (isCompact) {
            if (card.isDone) DoneDate(card.done, iconSize = 12.dp, fontSize = 11.sp, fontWeight = null)
            if (labels.isNotEmpty()) CompactCardLabels(labels)
        } else {
            if (card.isDone) DoneDate(card.done, iconSize = 14.dp, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (labels.isNotEmpty()) RegularCardLabels(labels)
            if (card.hasDetailsToShow) CardDetailsRow(card)
        }
    }
}

@Composable
private fun DoneDate(done: String?, iconSize: Dp, fontSize: TextUnit, fontWeight: FontWeight?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = stringResource(R.string.deck_card_completed),
            modifier = Modifier.size(iconSize),
            tint = DoneColor
        )
        Text(text = DateUtils.formatDueDate(done), fontSize = fontSize, color = DoneColor, fontWeight = fontWeight)
    }
}

@Composable
private fun CardDetailsRow(card: Card) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Null, and then it is not drawn, when the description has no task list: it is the same counter as on the web.
    val checklist = remember(card.description) { checklistProgressOf(card.description) }
    val attachmentCount = card.attachmentCount ?: 0

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!card.isDone) card.duedate?.let { DueDate(it) }
        if (!card.description.isNullOrBlank()) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Subject,
                contentDescription = stringResource(R.string.deck_has_description),
                modifier = Modifier.size(14.dp),
                tint = muted
            )
        }
        checklist?.let {
            Counter(
                icon = Icons.Outlined.CheckBox,
                description = stringResource(R.string.deck_checklist),
                text = "${it.done}/${it.total}",
                // Green when all are done, which is the signal the eye looks for when scanning a board.
                color = if (it.isComplete) DoneColor else muted
            )
        }
        if (attachmentCount > 0) {
            Counter(
                Icons.Outlined.AttachFile, stringResource(R.string.deck_attachments), attachmentCount.toString(), muted
            )
        }
        if (card.commentsCount > 0) {
            Counter(
                Icons.Outlined.ChatBubbleOutline,
                stringResource(R.string.deck_comments),
                card.commentsCount.toString(),
                muted
            )
        }
        card.assignedUsers?.takeIf { it.isNotEmpty() }?.let { users ->
            Spacer(modifier = Modifier.weight(1f))
            AssignedUsers(users)
        }
    }
}

@Composable
private fun Counter(icon: ImageVector, description: String, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(imageVector = icon, contentDescription = description, modifier = Modifier.size(14.dp), tint = color)
        Text(text = text, fontSize = 12.sp, color = color)
    }
}

@Composable
private fun RegularCardLabels(labels: List<Label>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEach { label ->
            val color = ColorUtils.parseColorString(label.color, fallback = Color.Gray)
            Surface(shape = RoundedCornerShape(16.dp), color = color) {
                Text(
                    text = label.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ColorUtils.getContrastColor(color),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactCardLabels(labels: List<Label>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        labels.forEach { label ->
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .widthIn(min = 20.dp, max = 50.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ColorUtils.parseColorString(label.color, fallback = Color.Gray))
            )
        }
    }
}

/** A clock if it is today and a calendar otherwise. */
@Composable
internal fun dueDateIcon(duedate: String): ImageVector {
    val isToday = remember(duedate) { DateUtils.isToday(duedate) }
    return if (isToday) Icons.Outlined.Schedule else Icons.Outlined.Event
}

@Composable
private fun DueDate(duedate: String) {
    val color = remember(duedate) { DateColors.getDateColors(duedate).second }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = dueDateIcon(duedate),
            contentDescription = stringResource(R.string.deck_due_date),
            modifier = Modifier.size(14.dp),
            tint = color
        )
        Text(text = remember(duedate) { DateUtils.formatDueDate(duedate) }, fontSize = 12.sp, color = color)
    }
}

@Composable
private fun AssignedUsers(users: List<AssignedUser>, max: Int = 3) {
    val overlap = 6.dp
    Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        users.take(max).forEachIndexed { index, user ->
            UserAvatar(
                uid = user.participant.uid,
                name = user.participant.displayname,
                size = 23.dp,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.offset(x = -overlap * index).avatarRing(Color.White, 1.dp)
            )
        }
        if (users.size > max) {
            Box(
                modifier = Modifier
                    .offset(x = -overlap * max)
                    .avatarRing(Color.White, 1.dp)
                    .size(23.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = stringResource(R.string.deck_more_users),
                    modifier = Modifier.size(12.dp),
                    tint = Color.White
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CardIndicatorsPreview() {
    AppTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DeckPreviewData.cards.forEach { CardIndicators(it, isCompact = false) }
        }
    }
}
