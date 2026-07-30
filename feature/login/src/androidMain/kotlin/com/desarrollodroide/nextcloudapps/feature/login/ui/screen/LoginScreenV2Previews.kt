package com.desarrollodroide.nextcloudapps.feature.login.ui.screen

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState

// ============== TABLET PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 7\"", device = "spec:width=600dp,height=1024dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewTablet7() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 10\"", device = "spec:width=800dp,height=1280dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewTablet10() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 10\" Landscape", device = "spec:width=1280dp,height=800dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewTablet10Landscape() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 7\" Manual Login", device = "spec:width=600dp,height=1024dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewTablet7ManualLogin() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(
                isVisible = true,
                username = "admin",
                password = "password123"
            ),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Pixel Tablet", device = Devices.PIXEL_TABLET)
@Composable
private fun LoginScreenV2PreviewPixelTablet() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

// ============== SMALL PHONE PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Small Phone", device = "spec:width=320dp,height=480dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewSmallPhone() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Small Phone Manual Login", device = "spec:width=320dp,height=480dp,dpi=160")
@Composable
private fun LoginScreenV2PreviewSmallPhoneManualLogin() {
    MaterialTheme {
        LoginScreenV2(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "cloud.example.com"),
            manualLoginState = ManualLoginState(
                isVisible = true,
                username = "admin",
                password = "password123"
            ),
            onNavigateToHome = {},
            onServerUrlChange = {},
            onStartLoginFlow = {},
            onToggleManualLogin = {},
            onManualUsernameChange = {},
            onManualPasswordChange = {},
            onRememberSessionChange = {},
            onManualLogin = {},
            onScannedLogin = {},
            onDismissWebView = {},
            clearErrors = {}
        )
    }
}
