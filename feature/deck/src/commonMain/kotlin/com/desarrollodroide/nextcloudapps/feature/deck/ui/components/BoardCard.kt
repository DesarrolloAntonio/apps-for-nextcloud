package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert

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
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(),
        label = "scale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                isPressed = true
                onClick()
            },
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Color indicator - smaller and cleaner
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ColorUtils.parseColorString(board.color))
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Board info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = board.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF37352F),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = (-0.01).sp
                )

                // Show "0 cards" in a very subtle way
                Text(
                    text = "0 cards",
                    fontSize = 12.sp,
                    color = Color(0xFF37352F).copy(alpha = 0.45f),
                    modifier = Modifier.padding(top = 1.dp),
                    letterSpacing = 0.sp
                )
            }

            // More options - very subtle
            IconButton(
                onClick = { /* TODO: Show board options */ },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options",
                    tint = Color(0xFF37352F).copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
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
        BoardCard(
            board = DeckPreviewData.sampleBoard,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun BoardCardPreviewNoShared() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoardLongTitle,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun BoardCardPreviewArchived() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoardArchived,
            onClick = {}
        )
    }
}
