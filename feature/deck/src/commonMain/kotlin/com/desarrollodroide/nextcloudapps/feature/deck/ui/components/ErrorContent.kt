package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun ErrorContent(
    error: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Error,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Something went wrong",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetry
            ) {
                Text("Retry")
            }
        }
    }
}

@Preview
@Composable
fun ErrorContentPreview() {
    MaterialTheme {
        ErrorContent(
            error = "Failed to load boards. Please check your connection.",
            onRetry = {}
        )
    }
}

@Preview
@Composable
fun ErrorContentPreviewShort() {
    MaterialTheme {
        ErrorContent(
            error = "Network error",
            onRetry = {}
        )
    }
}

@Preview
@Composable
fun ErrorContentPreviewLong() {
    MaterialTheme {
        ErrorContent(
            error = "Unable to connect to the server. Please check your internet connection and try again. If the problem persists, contact support.",
            onRetry = {}
        )
    }
}
