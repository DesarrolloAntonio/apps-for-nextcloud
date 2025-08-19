package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun ServerUrlTextField(
    serverUrl: String,
    serverErrorState: Boolean,
    onValueChange: (String) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = serverUrl,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text("Server URL") },
        placeholder = { Text("https://your-nextcloud.com") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Cloud,
                contentDescription = "Server Icon",
                tint = if (serverErrorState) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next
        ),
        isError = serverErrorState,
        supportingText = if (serverErrorState) {
            { Text("Please enter a valid URL", color = MaterialTheme.colorScheme.error) }
        } else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = MaterialTheme.colorScheme.error
        ),
        singleLine = true
    )
}
