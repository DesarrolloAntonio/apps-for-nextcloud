package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardCard(
    board: Board,
    onClick: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(),
        label = "scale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clickable {
                isPressed = true
                onClick()
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 1.dp,
            pressedElevation = 0.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Board icon with color background
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = ColorUtils.parseColorString(board.color).copy(alpha = 0.15f)
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Dashboard,
                        contentDescription = null,
                        tint = ColorUtils.parseColorString(board.color),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Board info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = board.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF1C1B1F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Members info
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color(0xFF757575)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${board.users.size} members",
                        fontSize = 13.sp,
                        color = Color(0xFF757575)
                    )
                }
            }

            // Owner avatar
            val displayName = board.owner.displayname
            if (displayName != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ColorUtils.parseColorString(board.color).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayName.firstOrNull()?.uppercase() ?: "?",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ColorUtils.parseColorString(board.color)
                    )
                }
            }
        }
    }
    
    // Reset pressed state after animation
    LaunchedEffect(isPressed) {
        if (isPressed) {
            kotlinx.coroutines.delay(150)
            isPressed = false
        }
    }
}

@Preview
@Composable
fun BoardCardPreview() {
    MaterialTheme {
        Surface(color = Color(0xFFE8E9EC)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoard,
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardPreviewNoShared() {
    MaterialTheme {
        Surface(color = Color(0xFFE8E9EC)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoardLongTitle,
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardPreviewArchived() {
    MaterialTheme {
        Surface(color = Color(0xFFE8E9EC)) {
            Box(modifier = Modifier.padding(16.dp)) {
                BoardCard(
                    board = DeckPreviewData.sampleBoardArchived,
                    onClick = {}
                )
            }
        }
    }
}