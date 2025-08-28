package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun CardItem(
    card: Card,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        shape = RoundedCornerShape(6.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            // Card title
            Text(
                text = card.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF1E1E1E),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )

            // Only show metadata if there's something to show
            val hasMetadata = card.labels?.isNotEmpty() == true ||
                             card.duedate != null ||
                             card.assignedUsers?.isNotEmpty() == true ||
                             card.commentsUnread > 0 ||
                             card.attachments?.isNotEmpty() == true

            if (hasMetadata) {
                Spacer(modifier = Modifier.height(8.dp))
                
                // Labels as small colored dots or text
                card.labels?.take(2)?.let { labels ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        labels.forEach { label ->
                            Text(
                                text = label.title,
                                fontSize = 11.sp,
                                color = Color(0xFF666666),
                                modifier = Modifier
                                    .background(
                                        color = Color(0xFFE8E8E8),
                                        shape = RoundedCornerShape(3.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Bottom row with icons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left side - metadata icons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Due date
                        card.duedate?.let { dueDate ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = if (card.overdue > 0) Color(0xFFE57373) else Color(0xFF888888)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = DateUtils.formatDueDate(dueDate),
                                    fontSize = 11.sp,
                                    color = if (card.overdue > 0) Color(0xFFE57373) else Color(0xFF888888)
                                )
                            }
                        }

                        // Comments
                        if (card.commentsUnread > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubbleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = Color(0xFF888888)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = card.commentsUnread.toString(),
                                    fontSize = 11.sp,
                                    color = Color(0xFF888888)
                                )
                            }
                        }

                        // Attachments
                        if (!card.attachments.isNullOrEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AttachFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = Color(0xFF888888)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = card.attachments!!.size.toString(),
                                    fontSize = 11.sp,
                                    color = Color(0xFF888888)
                                )
                            }
                        }
                    }

                    // Right side - assigned users (simplified)
                    if (!card.assignedUsers.isNullOrEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-4).dp)
                        ) {
                            card.assignedUsers!!.take(2).forEach { assignedUser ->
                                UserAvatar(
                                    user = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                                    size = 18.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun CardItemPreview() {
    MaterialTheme {
        CardItem(
            card = DeckPreviewData.sampleCard,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun CardItemPreviewSimple() {
    MaterialTheme {
        CardItem(
            card = DeckPreviewData.sampleCardSimple,
            onClick = {}
        )
    }
}
