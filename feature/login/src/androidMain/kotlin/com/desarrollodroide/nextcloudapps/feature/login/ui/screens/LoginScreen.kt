package com.desarrollodroide.nextcloudapps.feature.login.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.CredentialsActions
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
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** What can be done to sign in. */
internal data class LoginActions(
    val onServerUrlChange: (String) -> Unit,
    /** It goes on in the web page of the server. */
    val onConnect: () -> Unit,
    val onWebPageClose: () -> Unit,
    /** With the link of a QR. */
    val onScannedLogin: (String) -> Unit,
    val onErrorShown: () -> Unit,
    val credentials: CredentialsActions
)

@Composable
fun LoginScreenRoute(
    navigator: LoginNavigator,
    viewModel: LoginViewModel = koinViewModel()
) {
    val loginUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loginFormState by viewModel.loginFormState.collectAsStateWithLifecycle()
    val manualLoginState by viewModel.manualLoginState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LoginScreen(
        loginUiState = loginUiState,
        loginFormState = loginFormState,
        manualLoginState = manualLoginState,
        actions = LoginActions(
            onServerUrlChange = viewModel::updateServerUrl,
            onConnect = {
                focusManager.clearFocus()
                viewModel.startLoginFlow()
            },
            onWebPageClose = viewModel::dismissWebView,
            onScannedLogin = viewModel::loginWithScannedLink,
            onErrorShown = viewModel::clearErrors,
            credentials = CredentialsActions(
                onToggle = viewModel::toggleManualLogin,
                onUsernameChange = viewModel::updateManualUsername,
                onPasswordChange = viewModel::updateManualPassword,
                onRememberChange = viewModel::updateRememberSession,
                onSignIn = {
                    focusManager.clearFocus()
                    viewModel.performManualLogin()
                }
            )
        ),
        onNavigateToHome = navigator::goToHome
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
    actions: LoginActions,
    onNavigateToHome: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val webViewSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val credentialsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            actions.onErrorShown()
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
                    actions.onErrorShown()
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
        FloatingCloudsDecoration()
        LoginForm(loginFormState, loginUiState, actions, onScanQr = { showQrScanner = true })
        if (loginUiState is LoginUiState.CheckingServer) {
            LoadingDialog(message = stringResource(R.string.login_connecting_to_server))
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (manualLoginState.isVisible) {
        CredentialsBottomSheet(
            serverUrl = loginFormState.serverUrl,
            manualLoginState = manualLoginState,
            loginUiState = loginUiState,
            actions = actions.credentials,
            sheetState = credentialsSheetState
        )
    }
    if (showQrScanner) {
        QrScannerDialog(
            onScanned = { scanned ->
                // Closed BEFORE processing: if the link is good the login starts right away, and
                // if it is bad the message has to show on the login screen, not behind the
                // camera.
                showQrScanner = false
                actions.onScannedLogin(scanned)
            },
            onDismiss = { showQrScanner = false }
        )
    }
    if (loginUiState is LoginUiState.WaitingForBrowserLogin) {
        WebPageSheet(loginUiState.loginUrl, webViewSheetState, onClose = actions.onWebPageClose)
    }
}

/** The logo, the card with the address of the server and the links at the bottom. */
@Composable
private fun LoginForm(
    loginFormState: LoginFormState,
    loginUiState: LoginUiState,
    actions: LoginActions,
    onScanQr: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))
        // With a maximum width, for tablets.
        Column(
            modifier = Modifier.widthIn(max = 450.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LogoSection()
            Spacer(modifier = Modifier.height(32.dp))
            LoginCard(
                loginFormState = loginFormState,
                loginUiState = loginUiState,
                onServerUrlChange = actions.onServerUrlChange,
                onStartLoginFlow = actions.onConnect,
                onToggleManualLogin = actions.credentials.onToggle,
                onScanQr = onScanQr
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        FooterSection()
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * The camera, to read the QR. It goes in a full-screen `Dialog` and not in a sheet: the camera needs the full height,
 * and with a modal sheet the user can drag it halfway and leave half an image.
 */
@Composable
private fun QrScannerDialog(onScanned: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QrLoginScanner(onScanned = onScanned, onDismiss = onDismiss)
    }
}

/** The page of the server where the user signs in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebPageSheet(url: String, sheetState: SheetState, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        // With the sheet gestures enabled the WebView gets no vertical drags: the login page barely scrolls, and
        // dragging down CLOSES the sheet and cancels the login. It is closed with ✕ or Back.
        sheetGesturesEnabled = false,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null
    ) {
        LoginWebViewSheet(url = url, onClose = onClose)
    }
}
