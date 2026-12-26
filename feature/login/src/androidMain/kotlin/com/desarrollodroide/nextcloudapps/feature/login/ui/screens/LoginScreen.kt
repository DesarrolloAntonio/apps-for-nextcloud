package com.desarrollodroide.nextcloudapps.feature.login.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.login.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.ChangesToLoseDialog
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.CredentialsBottomSheet
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.FloatingCloudsDecoration
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.FooterSection
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LightSystemBarIcons
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LoadingDialog
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LoginCard
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LogoSection
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.QrLoginScanner
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.loginBackgroundBrush
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.login.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreenRoute(
    navigator: LoginNavigator,
    viewModel: LoginViewModel = koinViewModel()
) {
    val loginUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loginFormState by viewModel.loginFormState.collectAsStateWithLifecycle()
    val manualLoginState by viewModel.manualLoginState.collectAsStateWithLifecycle()

    LoginScreen(
        loginUiState = loginUiState,
        loginFormState = loginFormState,
        manualLoginState = manualLoginState,
        onNavigateToHome = { navigator.goToHome() },
        onServerUrlChange = viewModel::updateServerUrl,
        onStartLoginFlow = viewModel::startLoginFlow,
        onToggleManualLogin = viewModel::toggleManualLogin,
        onManualUsernameChange = viewModel::updateManualUsername,
        onManualPasswordChange = viewModel::updateManualPassword,
        onRememberSessionChange = viewModel::updateRememberSession,
        onManualLogin = viewModel::performManualLogin,
        onScannedLogin = viewModel::loginWithScannedLink,
        onDismissWebView = viewModel::dismissWebView,
        clearErrors = viewModel::clearErrors
    )

    loginFormState.changesToLose?.let { changes ->
        ChangesToLoseDialog(
            changes = changes.asString(LocalResources.current),
            onGoOn = { viewModel.answerChangesToLose(isLosingThem = true) },
            onCancel = { viewModel.answerChangesToLose(isLosingThem = false) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoginScreen(
    loginUiState: LoginUiState,
    loginFormState: LoginFormState,
    manualLoginState: ManualLoginState,
    onNavigateToHome: () -> Unit,
    onServerUrlChange: (String) -> Unit,
    onStartLoginFlow: () -> Unit,
    onToggleManualLogin: () -> Unit,
    onManualUsernameChange: (String) -> Unit,
    onManualPasswordChange: (String) -> Unit,
    onRememberSessionChange: (Boolean) -> Unit,
    onManualLogin: () -> Unit,
    onScannedLogin: (String) -> Unit,
    onDismissWebView: () -> Unit,
    clearErrors: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val webViewSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val credentialsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    var showQrScanner by rememberSaveable { mutableStateOf(false) }

    // Handle credentials sheet visibility
    LaunchedEffect(manualLoginState.isVisible) {
        if (manualLoginState.isVisible) {
            credentialsSheetState.show()
        } else {
            if (credentialsSheetState.isVisible) {
                credentialsSheetState.hide()
            }
            // Drop any pending error so the sheet doesn't reopen with a stale
            // message; the inline display reads straight from loginUiState.
            clearErrors()
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(loginUiState) {
        when (loginUiState) {
            is LoginUiState.Success -> onNavigateToHome()
            is LoginUiState.Error -> {
                // ModalBottomSheet renders in its own window above the host, so
                // a snackbar fired here would sit behind the sheet. While the
                // sheet is open, surface the error inline inside it instead.
                if (!manualLoginState.isVisible) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = loginUiState.message.asString(resources),
                            duration = SnackbarDuration.Short
                        )
                    }
                    clearErrors()
                }
            }
            is LoginUiState.WaitingForBrowserLogin -> webViewSheetState.show()
            else -> {
                if (webViewSheetState.isVisible) {
                    webViewSheetState.hide()
                }
            }
        }
    }

    if (loginUiState is LoginUiState.Success) return

    LightSystemBarIcons()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(loginBackgroundBrush())
    ) {
        // Floating clouds decoration
        FloatingCloudsDecoration()

        // Main content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Content container with max width for tablets
            Column(
                modifier = Modifier.widthIn(max = 450.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Logo section
                LogoSection()

                Spacer(modifier = Modifier.height(32.dp))

                // Login card
                LoginCard(
                    loginFormState = loginFormState,
                    loginUiState = loginUiState,
                    onServerUrlChange = onServerUrlChange,
                    onStartLoginFlow = {
                        focusManager.clearFocus()
                        onStartLoginFlow()
                    },
                    onToggleManualLogin = onToggleManualLogin,
                    onScanQr = { showQrScanner = true }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Footer
            FooterSection()

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Loading dialog
        if (loginUiState is LoginUiState.CheckingServer) {
            LoadingDialog(
                isLoading = true,
                message = stringResource(R.string.login_connecting_to_server)
            )
        }

        // Snackbar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Credentials bottom sheet
    if (manualLoginState.isVisible) {
        CredentialsBottomSheet(
            serverUrl = loginFormState.serverUrl,
            manualLoginState = manualLoginState,
            loginUiState = loginUiState,
            onManualUsernameChange = onManualUsernameChange,
            onManualPasswordChange = onManualPasswordChange,
            onRememberSessionChange = onRememberSessionChange,
            onManualLogin = {
                focusManager.clearFocus()
                onManualLogin()
            },
            onDismiss = onToggleManualLogin,
            sheetState = credentialsSheetState
        )
    }

    // QR reader. It goes in a full-screen Dialog and not in a sheet: the camera needs the full
    // height, and with a modal sheet the user can drag it halfway and leave half an image.
    if (showQrScanner) {
        Dialog(
            onDismissRequest = { showQrScanner = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            QrLoginScanner(
                onScanned = { scanned ->
                    // Closed BEFORE processing: if the link is good the login starts right away, and
                    // if it is bad the message has to show on the login screen, not behind the
                    // camera.
                    showQrScanner = false
                    onScannedLogin(scanned)
                },
                onDismiss = { showQrScanner = false }
            )
        }
    }

    // WebView bottom sheet
    if (loginUiState is LoginUiState.WaitingForBrowserLogin) {
        ModalBottomSheet(
            onDismissRequest = onDismissWebView,
            sheetState = webViewSheetState,
            // With the sheet gestures enabled the WebView gets no vertical drags: the login page barely scrolls, and
            // dragging down CLOSES the sheet and cancels the login. It is closed with ✕ or Back.
            sheetGesturesEnabled = false,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            dragHandle = null
        ) {
            LoginWebViewSheet(
                url = loginUiState.loginUrl,
                onClose = onDismissWebView
            )
        }
    }
}
