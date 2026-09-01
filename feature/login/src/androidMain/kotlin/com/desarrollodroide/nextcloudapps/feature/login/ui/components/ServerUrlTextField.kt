package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.login.model.ServerValidationUiState

/**
 * Login-screen input for the Nextcloud server URL.
 *
 * Renders three pieces of inline feedback driven by [validationState]:
 *  - **Trailing icon** — spinner while [ServerValidationUiState.Checking],
 *    green check for [ServerValidationUiState.Valid], red error icon for
 *    [ServerValidationUiState.Invalid]. Idle shows nothing.
 *  - **Border colour** — turns red only on a hard, visible failure
 *    (syntax error via [serverErrorState] or Invalid validation). Staying
 *    neutral while Checking avoids "border flashing on every keystroke".
 *  - **Supporting text** — three mutually-exclusive messages: syntax error
 *    > server-version green text > validation error red text.
 */
@Composable
fun ServerUrlTextField(
    serverUrl: String,
    serverErrorState: Boolean,
    validationState: ServerValidationUiState,
    onValueChange: (String) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isInvalidValidation = validationState is ServerValidationUiState.Invalid
    val isError = serverErrorState || isInvalidValidation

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
                tint = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        trailingIcon = {
            // Show live-validation feedback only when there's no syntax
            // error — the error border already tells that story, and the
            // regex check is authoritative over /status.php until the URL
            // actually parses.
            if (!serverErrorState) {
                when (validationState) {
                    ServerValidationUiState.Checking -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    is ServerValidationUiState.Valid -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Server reachable",
                            tint = Color(0xFF2E7D32)
                        )
                    }
                    is ServerValidationUiState.Invalid -> {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Server unreachable",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    ServerValidationUiState.Idle -> Unit
                }
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next
        ),
        isError = isError,
        supportingText = supportingTextFor(serverErrorState, validationState),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = MaterialTheme.colorScheme.error
        ),
        singleLine = true
    )
}

/**
 * Returns the supporting-text composable for the field, or `null` to hide
 * it entirely. Mutually exclusive: syntax error wins over validation
 * outcome — no reason to tell the user the server is unreachable when the
 * URL isn't parseable in the first place.
 */
private fun supportingTextFor(
    serverErrorState: Boolean,
    validationState: ServerValidationUiState,
): (@Composable () -> Unit)? {
    return when {
        serverErrorState -> {
            {
                Text(
                    text = "Please enter a valid URL",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        validationState is ServerValidationUiState.Valid -> {
            {
                Text(
                    text = if (validationState.version.isNotBlank()) {
                        "Nextcloud ${validationState.version}"
                    } else {
                        "Nextcloud server detected"
                    },
                    color = Color(0xFF2E7D32)
                )
            }
        }
        validationState is ServerValidationUiState.Invalid -> {
            {
                Text(
                    text = validationState.message,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        else -> null
    }
}
