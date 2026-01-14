package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime

@Composable
fun NewsItemCard(
    item: NewsItem,
    feedTitle: String?,
    onClick: () -> Unit,
    onStarClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    showThumbnails: Boolean = true,
    dimReadArticles: Boolean = false,
    onToggleRead: (() -> Unit)? = null
) {
    val cardAlpha = if (dimReadArticles && !item.unread) 0.6f else 1f

    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(cardAlpha)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                item.unread -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Unread indicator
            if (item.unread) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .align(Alignment.CenterVertically)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            // Thumbnail - placeholder for now (Coil AsyncImage is Android-specific in some KMM setups)
            // Can be enabled when coil3 is properly configured for commonMain
            // if (showThumbnails) { ... }

            Column(
                modifier = Modifier.weight(1f)
            ) {
                // Feed title
                feedTitle?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                // Article title
                Text(
                    text = item.title ?: "No title",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.unread) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Body preview
                item.body?.let { body ->
                    val preview = HtmlUtils.stripHtmlTagsForPreview(body).take(100)
                    if (preview.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Author and date
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item.author?.let { author ->
                        Text(
                            text = author,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = " · ",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    item.pubDate?.let { timestamp ->
                        Text(
                            text = formatRelativeDate(timestamp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Star button
            IconButton(
                onClick = onStarClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (item.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (item.starred) "Unstar" else "Star",
                    tint = if (item.starred) Color(0xFFFFB300) else if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/**
 * Formats timestamp as relative date (e.g., "2 hours ago", "Yesterday")
 */
@OptIn(ExperimentalTime::class)
private fun formatRelativeDate(timestamp: Long): String {
    return try {
        val instant = Instant.fromEpochSeconds(timestamp)
        val now = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())

        // Calculate difference in days
        val daysDiff = (now.date.toEpochDays() - localDateTime.date.toEpochDays()).toLong()

        // For same day, calculate hours/minutes
        if (daysDiff == 0L) {
            val hoursDiff = now.hour - localDateTime.hour
            val minutesDiff = (now.hour * 60 + now.minute) - (localDateTime.hour * 60 + localDateTime.minute)

            return when {
                minutesDiff < 1 -> "Just now"
                minutesDiff < 60 -> "${minutesDiff}m ago"
                hoursDiff < 24 -> "${hoursDiff}h ago"
                else -> "Today"
            }
        }

        when {
            daysDiff == 1L -> "Yesterday"
            daysDiff < 7L -> "${daysDiff}d ago"
            localDateTime.year == now.year -> {
                "${localDateTime.dayOfMonth} ${localDateTime.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
            }
            else -> {
                "${localDateTime.dayOfMonth}/${localDateTime.monthNumber}/${localDateTime.year}"
            }
        }
    } catch (e: Exception) {
        ""
    }
}

