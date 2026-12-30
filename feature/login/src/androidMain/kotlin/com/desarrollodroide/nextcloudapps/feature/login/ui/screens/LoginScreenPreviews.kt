package com.desarrollodroide.nextcloudapps.feature.login.ui.screens

import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.CredentialsActions
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ScreenSizePreviews
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

private val previewActions = LoginActions(
    onServerUrlChange = {},
    onConnect = {},
    onWebPageClose = {},
    onScannedLogin = {},
    onErrorShown = {},
    credentials = CredentialsActions(
        onToggle = {},
        onUsernameChange = {},
        onPasswordChange = {},
        onRememberChange = {},
        onSignIn = {}
    )
)

private val typed = LoginFormState(serverUrl = "cloud.example.com")

@Composable
private fun ScreenPreview(
    form: LoginFormState = typed,
    uiState: LoginUiState = LoginUiState.Empty,
    credentials: ManualLoginState = ManualLoginState()
) {
    AppTheme { LoginScreen(uiState, form, credentials, previewActions, onNavigateToHome = {}) }
}

@ThemePreviews
@ScreenSizePreviews
@Composable
private fun LoginPreview() = ScreenPreview()

@ThemePreviews
@Composable
private fun LoginEmptyPreview() = ScreenPreview(LoginFormState())

@ThemePreviews
@Composable
private fun LoginServerFoundPreview() =
    ScreenPreview(typed.copy(serverValidation = ServerValidationUiState.Valid(version = "33.0.0")))

@ThemePreviews
@Composable
private fun LoginInvalidAddressPreview() = ScreenPreview(LoginFormState(serverUrl = "invalid", urlError = true))

@ThemePreviews
@Composable
private fun LoginLoadingPreview() = ScreenPreview(uiState = LoginUiState.Loading)

@ThemePreviews
@ScreenSizePreviews
@Composable
private fun LoginWithCredentialsPreview() =
    ScreenPreview(credentials = ManualLoginState(isVisible = true, username = "admin", password = "password123"))
