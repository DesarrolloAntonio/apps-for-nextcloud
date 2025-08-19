package com.desarrollodroide.nextcloudapps.feature.auth.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun UserTextField(
    user: String,
    userError: Boolean,
    onUserChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(modifier = modifier) {
        OutlinedTextField(
            value = user,
            onValueChange = onUserChange,
            leadingIcon = {
                Icon(
                    tint = Color.Gray,
                    imageVector = Icons.Filled.Person,
                    contentDescription = "Username"
                )
            },
            placeholder = {
                Text(
                    text = "Username",
                    color = Color.Gray
                )
            },
            label = {
                Text("Username or Email")
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            singleLine = true,
            maxLines = 1,
            isError = userError,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = colorScheme.surface,
                focusedContainerColor = colorScheme.surface,
                unfocusedBorderColor = Color.Transparent,
                focusedBorderColor = Color(0xFF0082C9)
            ),
            shape = RoundedCornerShape(30.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next
            )
        )

        Crossfade(
            targetState = userError,
            label = "Error Message"
        ) { isError ->
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, start = 16.dp),
                textAlign = TextAlign.Start,
                color = colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                text = if (isError) "Username is required" else ""
            )
        }
    }
}
