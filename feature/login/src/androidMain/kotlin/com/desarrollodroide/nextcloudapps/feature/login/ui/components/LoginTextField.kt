package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.login.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
internal fun StyledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isError: Boolean = false,
    errorMessage: String? = null,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    validationState: ServerValidationUiState? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /**
     * What this field is for the system password manager. Without it Android offers neither to save nor to fill, and
     * the app itself does not store the password **on purpose**. The equivalent of `textContentType` on iOS.
     */
    contentType: ContentType? = null,
    modifier: Modifier = Modifier
) {
    // Promote Invalid inline-validation to the same red-border error treatment
    // we use for syntax errors — one visual story for "this URL is no good".
    val invalidValidation = validationState is ServerValidationUiState.Invalid
    val effectiveError = isError || invalidValidation

    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (contentType != null) {
                        Modifier.semantics { this.contentType = contentType }
                    } else {
                        Modifier
                    }
                ),
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (effectiveError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = when {
                isPassword && onTogglePasswordVisibility != null -> {
                    {
                        IconButton(onClick = onTogglePasswordVisibility) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Default.Visibility
                                } else {
                                    Icons.Default.VisibilityOff
                                },
                                contentDescription = stringResource(
                                    if (passwordVisible) R.string.login_hide_password else R.string.login_show_password
                                )
                            )
                        }
                    }
                }
                // Suppress inline-validation feedback while a syntax error is
                // on screen: the red border already tells the story, and the
                // regex check is authoritative over /status.php until the URL
                // actually parses.
                !isError && validationState is ServerValidationUiState.Checking -> {
                    {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                !isError && validationState is ServerValidationUiState.Valid -> {
                    {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.login_server_reachable),
                            tint = Color(0xFF2E7D32)
                        )
                    }
                }
                !isError && validationState is ServerValidationUiState.Invalid -> {
                    {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = stringResource(R.string.login_server_unreachable),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                else -> null
            },
            visualTransformation = if (isPassword && !passwordVisible) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            isError = effectiveError,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor = MaterialTheme.colorScheme.error,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                // Material's default (full onSurfaceVariant) is barely distinguishable from typed text: the server
                // example would look like an already filled-in value.
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        )

        // Three mutually-exclusive supporting messages, in priority order:
        //   1. Syntax error (red)     — authoritative; hides everything else.
        //   2. Inline Valid (green)   — "Nextcloud <version>" confirmation.
        //   3. Inline Invalid (red)   — the classified reason we couldn't talk
        //      to the server.
        when {
            isError && errorMessage != null -> {
                Row(
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Cloud,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            validationState is ServerValidationUiState.Valid -> {
                Text(
                    text = if (validationState.version.isNotBlank()) {
                        stringResource(R.string.login_nextcloud_version, validationState.version)
                    } else {
                        stringResource(R.string.login_nextcloud_server_detected)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF2E7D32),
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                )
            }
            validationState is ServerValidationUiState.Invalid -> {
                Text(
                    text = validationState.message.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                )
            }
        }
    }
}
