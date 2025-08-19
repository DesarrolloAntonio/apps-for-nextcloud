package com.desarrollodroide.nextcloudapps.feature.auth.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun ServerUrlTextField(
    serverUrl: String,
    serverErrorState: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme

    Column(modifier = modifier) {
        OutlinedTextField(
            value = serverUrl,
            onValueChange = onValueChange,
            leadingIcon = {
                Icon(
                    tint = Color.Gray,
                    imageVector = Icons.Filled.Link,
                    contentDescription = "Server URL"
                )
            },
            placeholder = {
                Text(
                    text = "cloud.example.com",
                    color = Color.Gray
                )
            },
            label = {
                Text("Nextcloud Server URL")
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                },
            singleLine = true,
            maxLines = 1,
            isError = serverErrorState,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = colorScheme.surface,
                focusedContainerColor = colorScheme.surface,
                unfocusedBorderColor = Color.Transparent,
                focusedBorderColor = Color(0xFF0082C9) // Nextcloud blue
            ),
            shape = RoundedCornerShape(30.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next
            )
        )

        Crossfade(
            targetState = serverErrorState,
            label = "Error Message"
        ) { isError ->
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, start = 16.dp),
                textAlign = TextAlign.Start,
                color = colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                text = if (isError) "Invalid server URL or not a Nextcloud server" else ""
            )
        }
    }
}
