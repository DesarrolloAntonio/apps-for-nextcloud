package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun UserAvatar(
    user: String,
    size: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = user.take(2).uppercase(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Preview
@Composable
fun UserAvatarPreview() {
    MaterialTheme {
        UserAvatar(
            user = "John Doe",
            size = 40.dp
        )
    }
}

@Preview
@Composable
fun UserAvatarPreviewSmall() {
    MaterialTheme {
        UserAvatar(
            user = "Jane Smith",
            size = 24.dp
        )
    }
}

@Preview
@Composable
fun UserAvatarPreviewMultiple() {
    MaterialTheme {
        Row {
            UserAvatar(
                user = "Alice",
                size = 32.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            UserAvatar(
                user = "Bob",
                size = 32.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            UserAvatar(
                user = "Charlie",
                size = 32.dp
            )
        }
    }
}
