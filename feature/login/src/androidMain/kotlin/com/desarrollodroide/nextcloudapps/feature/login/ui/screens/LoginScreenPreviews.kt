package com.desarrollodroide.nextcloudapps.feature.login.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ManualLoginState
import com.desarrollodroide.nextcloudapps.ui.R as UiR

// ============== TABLET PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "Tablet 7\"", device = "spec:width=600dp,height=1024dp,dpi=160")
@Composable
private fun LoginScreenPreviewTablet7() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewTablet10() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewTablet10Landscape() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewTablet7ManualLogin() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewPixelTablet() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewSmallPhone() {
    MaterialTheme {
        LoginScreen(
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
private fun LoginScreenPreviewSmallPhoneManualLogin() {
    MaterialTheme {
        LoginScreen(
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
@Preview
@Composable
private fun LoginScreenPreviewEmpty() {
    MaterialTheme {
        LoginScreen(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(),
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
@Preview
@Composable
private fun LoginScreenPreviewWithUrl() {
    MaterialTheme {
        LoginScreen(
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
@Preview
@Composable
private fun LoginScreenPreviewManualLogin() {
    MaterialTheme {
        LoginScreen(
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
@Preview
@Composable
private fun LoginScreenPreviewLoading() {
    MaterialTheme {
        LoginScreen(
            loginUiState = LoginUiState.Loading,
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
@Preview
@Composable
private fun LoginScreenPreviewError() {
    MaterialTheme {
        LoginScreen(
            loginUiState = LoginUiState.Empty,
            loginFormState = LoginFormState(serverUrl = "invalid", urlError = true),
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
