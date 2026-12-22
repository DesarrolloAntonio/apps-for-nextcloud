package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.checklistProgressOf
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import com.desarrollodroide.nextcloudapps.model.deck.userInitial
import com.desarrollodroide.nextcloudapps.model.deck.Label
import androidx.compose.ui.tooling.preview.Preview
import kotlin.math.abs

@Composable
fun CardIndicators(
    card: Card,
    isDone: Boolean = false,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (isCompact) {
        CompactCardIndicatorsContent(
            card = card,
            isDone = isDone,
            modifier = modifier
        )
    } else {
        RegularCardIndicatorsContent(
            card = card,
            isDone = isDone,
            modifier = modifier
        )
    }
}

@Composable
private fun RegularCardIndicatorsContent(
    card: Card,
    isDone: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // If completed, show the completion date in green with a check
        if (isDone && card.done != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.deck_card_completed),
                    modifier = Modifier.size(14.dp),
                    tint = Color(0xFF4CAF50)
                )
                
                Text(
                    text = DateUtils.formatDueDate(card.done),
                    fontSize = 12.sp,
                    color = Color(0xFF4CAF50),
                    fontWeight = FontWeight.Medium
                )
            }
        }
        
        // Tags/Labels
        val labels = card.labels
        if (!labels.isNullOrEmpty()) {
            RegularCardLabels(labels = labels)
        }

        // Bottom indicators row
        val attachmentCount = card.attachmentCount ?: 0
        val assignedUsers = card.assignedUsers

                // "3/5" counter of the task list in the description, like the web.
        val checklist = remember(card.description) { checklistProgressOf(card.description) }

        val showIndicators = (!isDone && card.duedate != null) ||
                attachmentCount > 0 ||
                card.commentsCount > 0 ||
                !card.description.isNullOrBlank() ||
                !assignedUsers.isNullOrEmpty()

        if (showIndicators) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Due date indicator (only if not completed)
                if (!isDone) {
                    card.duedate?.let { duedate ->
                        RegularDueDateIndicator(
                            duedate = duedate,
                            isDone = false
                        )
                    }
                }

                // Description indicator (just icon, no text)
                if (!card.description.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Subject,
                        contentDescription = stringResource(R.string.deck_has_description),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Checklist "3/5": only when the description really has checkboxes.
                checklist?.let { ChecklistIndicator(progress = it) }

                // Attachments indicator
                if (attachmentCount > 0) {
                    AttachmentIndicator(count = attachmentCount)
                }

                // Comments indicator (show total count)
                if (card.commentsCount > 0) {
                    CommentsIndicator(count = card.commentsCount)
                }

                // Assigned users
                if (!assignedUsers.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.weight(1f))
                    AssignedUsersIndicator(
                        users = assignedUsers
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactCardIndicatorsContent(
    card: Card,
    isDone: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // If completed, show the completion date in green with a check
        if (isDone && card.done != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.deck_card_completed),
                    modifier = Modifier.size(12.dp),
                    tint = Color(0xFF4CAF50)
                )
                
                Text(
                    text = DateUtils.formatDueDate(card.done),
                    fontSize = 11.sp,
                    color = Color(0xFF4CAF50)
                )
            }
        }
        
        // Labels as colored rectangles - only show these in compact mode
        val labelsList = card.labels
        if (!labelsList.isNullOrEmpty()) {
            CompactCardLabels(
                labels = labelsList,
            )
        }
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
            val backgroundColor = parseHexColor(label.color)
            val textColor = getContrastColor(backgroundColor)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = backgroundColor
            ) {
                Text(
                    text = label.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun getContrastColor(color: Color): Color {
    val luma = 0.2126 * color.red + 0.7152 * color.green + 0.0722 * color.blue
    return if (luma > 0.5) Color.Black else Color.White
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
                    .background(parseHexColor(label.color))
            )
        }
    }
}

@Composable
private fun RegularDueDateIndicator(
    duedate: String,
    isDone: Boolean
) {
    val formattedDate = remember(duedate) {
        DateUtils.formatDueDate(duedate)
    }
    
    val (backgroundColor, textColor) = if (isDone) {
        Pair(Color(0xFF4CAF50).copy(alpha = 0.2f), Color(0xFF4CAF50))
    } else {
        val proximityLevel = remember(duedate) {
            DateUtils.getProximityLevel(duedate)
        }
        DateColors.getProximityColors(proximityLevel, 1f)
    }
    
    val isToday = if (isDone) {
        false
    } else {
        val proximityLevel = remember(duedate) {
            DateUtils.getProximityLevel(duedate)
        }
        proximityLevel == 1 || (proximityLevel == 0 && DateUtils.isToday(duedate))
    }
    
    val dateIcon = if (isToday) {
        Icons.Outlined.Schedule
    } else {
        Icons.Outlined.Event
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Only show the dot indicator if it is NOT completed and is overdue
        if (!isDone) {
            val proximityLevel = remember(duedate) {
                DateUtils.getProximityLevel(duedate)
            }
            if (proximityLevel >= 3) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(textColor)
                )
            }
        }

        Icon(
            imageVector = dateIcon,
            contentDescription = stringResource(R.string.deck_due_date),
            modifier = Modifier.size(14.dp),
            tint = textColor
        )

        Text(
            text = formattedDate,
            fontSize = 12.sp,
            color = textColor
        )
    }
}

@Composable
private fun CompactDueDateIndicator(
    duedate: String,
    isDone: Boolean
) {
    val (backgroundColor, textColor) = if (isDone) {
        Pair(Color(0xFF4CAF50).copy(alpha = 0.2f), Color(0xFF4CAF50))
    } else {
        val proximityLevel = remember(duedate) {
            DateUtils.getProximityLevel(duedate)
        }
        DateColors.getProximityColors(proximityLevel, 1f)
    }
    
    val isToday = if (isDone) {
        false
    } else {
        val proximityLevel = remember(duedate) {
            DateUtils.getProximityLevel(duedate)
        }
        proximityLevel == 1 || (proximityLevel == 0 && DateUtils.isToday(duedate))
    }
    
    val dateIcon = if (isToday) {
        Icons.Outlined.Schedule
    } else {
        Icons.Outlined.Event
    }

    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = dateIcon,
            contentDescription = stringResource(R.string.deck_due_date),
            modifier = Modifier.size(10.dp),
            tint = textColor
        )
    }
}

/**
 * "3/5" of the task list in the description. It turns green when all are done, which is the
 * signal the eye looks for when scanning a board.
 */
@Composable
private fun ChecklistIndicator(progress: com.desarrollodroide.nextcloudapps.model.deck.ChecklistProgress) {
    val tint = if (progress.isComplete) {
        Color(0xFF4CAF50)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.CheckBox,
            contentDescription = stringResource(R.string.deck_checklist),
            modifier = Modifier.size(14.dp),
            tint = tint
        )

        Text(
            text = "${progress.done}/${progress.total}",
            fontSize = 12.sp,
            color = tint
        )
    }
}

@Composable
private fun AttachmentIndicator(count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.AttachFile,
            contentDescription = stringResource(R.string.deck_attachments),
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = count.toString(),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CommentsIndicator(count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.ChatBubbleOutline,
            contentDescription = stringResource(R.string.deck_comments),
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = count.toString(),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AssignedUsersIndicator(
    users: List<AssignedUser>,
    modifier: Modifier = Modifier
) {
    val maxUsers = 3
    val userSize =  25.dp
    val fontSize = 16.sp
    val overlapOffset = 6.dp
    
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        users.take(maxUsers).forEachIndexed { index, user ->
            val initial = userInitial(user.participant.displayname, user.participant.uid)
            val backgroundColor = parseHexColor(userColorHex(user.participant.uid))
            
            Box(
                modifier = Modifier
                    .offset(x = if (index > 0) (-overlapOffset * index) else 0.dp)
                    .size(userSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(backgroundColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    fontSize = fontSize,
                    fontWeight =  FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }

        if (users.size > maxUsers) {
            // Multiple-users icon
            Box(
                modifier = Modifier
                    .offset(x = (-overlapOffset * maxUsers))
                    .size(userSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(1.dp)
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

private fun parseHexColor(hexColor: String): Color {
    return try {
        val color = hexColor.removePrefix("#")
        val colorInt = color.toLong(16)
        Color(
            red = ((colorInt shr 16) and 0xFF) / 255f,
            green = ((colorInt shr 8) and 0xFF) / 255f,
            blue = (colorInt and 0xFF) / 255f
        )
    } catch (e: Exception) {
        Color.Gray
    }
}

@Preview
@Composable
private fun CardIndicatorsRegularPreview() {
    val sampleCard = DeckPreviewData.sampleCard
    MaterialTheme {
        CardIndicators(card = sampleCard)
    }
}

@Preview
@Composable
private fun CardIndicatorsRegularPreview2() {
    val sampleCard = DeckPreviewData.sampleCard
    MaterialTheme {
        CardIndicators(card = sampleCard)
    }
}
