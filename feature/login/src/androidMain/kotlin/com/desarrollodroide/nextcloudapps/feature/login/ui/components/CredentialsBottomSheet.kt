package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.login.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done to sign in with a name and a password. */
internal data class CredentialsActions(
    /** Opens the sheet or closes it. */
    val onToggle: () -> Unit,
    val onUsernameChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onRememberChange: (Boolean) -> Unit,
    val onSignIn: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CredentialsBottomSheet(
    serverUrl: String,
    manualLoginState: ManualLoginState,
    loginUiState: LoginUiState,
    actions: CredentialsActions,
    sheetState: SheetState
) {
    val usernameFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    val isLoading = loginUiState is LoginUiState.Loading ||
            loginUiState is LoginUiState.CheckingServer

    val canSignIn = serverUrl.isNotBlank() &&
            manualLoginState.username.isNotBlank() &&
            manualLoginState.password.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = actions.onToggle,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.widthIn(max = 500.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // In landscape the sheet is short; once the keyboard opens it
                // covers the lower fields. Make the content scrollable and pad
                // it by the IME height so the password field and Sign In button
                // can always be scrolled above the keyboard.
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header with close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.login_login_with_credentials),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = actions.onToggle,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(UiR.string.common_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = stringResource(R.string.login_enter_your_username_and_password_for, serverUrl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Username field
            StyledTextField(
                value = manualLoginState.username,
                onValueChange = actions.onUsernameChange,
                placeholder = stringResource(R.string.login_username),
                leadingIcon = Icons.Default.Person,
                contentType = ContentType.Username,
                isError = manualLoginState.usernameError != null,
                errorMessage = manualLoginState.usernameError?.asString(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { passwordFocusRequester.requestFocus() }
                ),
                modifier = Modifier.focusRequester(usernameFocusRequester)
            )

            // Password field
            StyledTextField(
                value = manualLoginState.password,
                onValueChange = actions.onPasswordChange,
                placeholder = stringResource(R.string.login_password),
                leadingIcon = Icons.Default.Lock,
                contentType = ContentType.Password,
                isError = manualLoginState.passwordError != null,
                errorMessage = manualLoginState.passwordError?.asString(),
                isPassword = true,
                passwordVisible = passwordVisible,
                onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = { actions.onSignIn() }
                ),
                modifier = Modifier.focusRequester(passwordFocusRequester)
            )

            // Remember me toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Switch(
                    checked = manualLoginState.rememberSession,
                    onCheckedChange = actions.onRememberChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.login_remember_username_and_server),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.login_your_password_is_never_saved_here_your),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Inline error: while the sheet is open, the host's snackbar would
            // be hidden behind it, so route LoginUiState.Error here.
            if (loginUiState is LoginUiState.Error) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = loginUiState.message.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sign In button
            Button(
                onClick = actions.onSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                enabled = canSignIn && !isLoading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    // Material's "disabled" values: a fixed grey would look like an active
                    // button on the dark background.
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = if (canSignIn) 8.dp else 0.dp
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    // No color of its own, so the disabled state looks dimmed (the button's contentColor).
                    Text(
                        text = stringResource(R.string.login_sign_in),
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null
                    )
                }
            }
        }
    }
}
