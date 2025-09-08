package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label

@Composable
fun CardIndicators(
    card: Card,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Tags/Labels
        val labels = card.labels
        if (!labels.isNullOrEmpty()) {
            CardLabels(labels = labels)
        }

        // Bottom indicators row
        val attachmentCount = card.attachmentCount ?: 0
        val assignedUsers = card.assignedUsers

        val showIndicators = card.duedate != null ||
                attachmentCount > 0 ||
                card.commentsUnread > 0 ||
                !assignedUsers.isNullOrEmpty()

        if (showIndicators) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Due date indicator
                card.duedate?.let { duedate ->
                    DueDateIndicator(
                        duedate = duedate,
                        isOverdue = card.overdue > 0
                    )
                }

                // Attachments indicator
                if (attachmentCount > 0) {
                    AttachmentIndicator(count = attachmentCount)
                }

                // Comments indicator
                if (card.commentsUnread > 0) {
                    CommentsIndicator(count = card.commentsUnread)
                }

                // Assigned users
                if (!assignedUsers.isNullOrEmpty()) {
                    AssignedUsersIndicator(
                        users = assignedUsers,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CardLabels(labels: List<Label>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.take(3).forEach { label ->
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = parseHexColor(label.color).copy(alpha = 0.2f)
            ) {
                Text(
                    text = label.title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = parseHexColor(label.color),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (labels.size > 3) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "+${labels.size - 3}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun DueDateIndicator(
    duedate: String,
    isOverdue: Boolean
) {
    val formattedDate = remember(duedate) {
        try {
            // Simple date parsing - just extract the date part
            val datePart = duedate.substringBefore("T")
            val parts = datePart.split("-")
            if (parts.size == 3) {
                "${parts[2]}/${parts[1]}"  // DD/MM format
            } else {
                duedate
            }
        } catch (e: Exception) {
            duedate
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isOverdue) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE53935))
            )
        }

        Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Due date",
            modifier = Modifier.size(14.dp),
            tint = if (isOverdue) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = formattedDate,
            fontSize = 12.sp,
            color = if (isOverdue) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant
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
            imageVector = Icons.Default.AttachFile,
            contentDescription = "Attachments",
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
            imageVector = Icons.Default.ChatBubbleOutline,
            contentDescription = "Comments",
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
    users: List<com.desarrollodroide.nextcloudapps.model.deck.AssignedUser>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        users.take(2).forEach { user ->
            Surface(
                modifier = Modifier.size(20.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = user.participant.displayname?.firstOrNull()?.toString()
                            ?: user.participant.uid.firstOrNull()?.toString()
                            ?: "?",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (users.size > 2) {
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = "+${users.size - 2}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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


@Preview()
@Composable
private fun CardIndicatorsPreview() {
    val sampleCard =  DeckPreviewData.sampleCardSimple
    MaterialTheme {
        CardIndicators(card = sampleCard)
    }
}
