package com.desarrollodroide.nextcloudapps.feature.login.ui.screen

import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import com.desarrollodroide.nextcloudapps.model.AppLinks
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.model.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LoadingDialog
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.LoginWebView
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.QrLoginScanner
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.isQrLoginScannerAvailable
import com.desarrollodroide.nextcloudapps.feature.login.ui.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import kotlinx.coroutines.launch
import androidx.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel


// QA-A1-04: el login era la única pantalla que no siguió el rediseño — azul de Nextcloud fijo
// mientras el resto de la app es terracota (y cambia con la paleta que elija el usuario). El
// degradado se calcula ahora del tema, oscureciendo el color primario, así vale en claro y en
// oscuro y con las nueve paletas.
@Composable
private fun loginBackgroundBrush(): Brush {
    val base = MaterialTheme.colorScheme.primary
    return Brush.linearGradient(
        colors = listOf(
            base,
            lerp(base, Color.Black, 0.35f),
            lerp(base, Color.Black, 0.72f),
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreenV2Route(
    navigator: LoginNavigator,
    viewModel: LoginViewModel = koinViewModel()
) {
    val loginUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loginFormState by viewModel.loginFormState.collectAsStateWithLifecycle()
    val manualLoginState by viewModel.manualLoginState.collectAsStateWithLifecycle()

    LoginScreenV2(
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoginScreenV2(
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
                            message = loginUiState.message,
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
                LogoSectionV2()

                Spacer(modifier = Modifier.height(32.dp))

                // Login card
                LoginCardV2(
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
            FooterSectionV2()

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Loading dialog
        if (loginUiState is LoginUiState.CheckingServer) {
            LoadingDialog(
                isLoading = true,
                message = "Connecting to server..."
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

    // Lector de QR. Va en un Dialog a pantalla completa y no en una hoja: la cámara necesita todo
    // el alto, y con una hoja modal el usuario puede arrastrarla a medias y dejar media imagen.
    if (showQrScanner) {
        Dialog(
            onDismissRequest = { showQrScanner = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            QrLoginScanner(
                onScanned = { scanned ->
                    // Se cierra ANTES de procesar: si el enlace es bueno el login arranca ya, y si
                    // es malo el mensaje tiene que verse en la pantalla de login, no detrás de la
                    // cámara.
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
            // QA17-01-07: con los gestos de la hoja activos, el WebView no recibía los arrastres
            // verticales: la página del login casi no se desplazaba (en horizontal «Log in» quedaba
            // fuera) y arrastrar hacia abajo CERRABA la hoja y cancelaba el login. Se cierra con ✕
            // o con Atrás, que siguen funcionando.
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

@Composable
private fun FloatingCloudsDecoration() {
    Box(modifier = Modifier.fillMaxSize()) {
        // Cloud 1 - top left
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(80.dp)
                .offset(x = (-20).dp, y = 60.dp),
            tint = Color.White.copy(alpha = 0.1f)
        )

        // Cloud 2 - top right
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(60.dp)
                .align(Alignment.TopEnd)
                .offset(x = 10.dp, y = 100.dp),
            tint = Color.White.copy(alpha = 0.08f)
        )

        // Cloud 3 - middle
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(50.dp)
                .align(Alignment.CenterEnd)
                .offset(x = 20.dp, y = (-50).dp),
            tint = Color.White.copy(alpha = 0.06f)
        )

        // Cloud 4 - bottom left
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(45.dp)
                .align(Alignment.BottomStart)
                .offset(x = 30.dp, y = (-100).dp),
            tint = Color.White.copy(alpha = 0.05f)
        )
    }
}

@Composable
private fun LogoSectionV2() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Glow effect behind cloud icon
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(140.dp)
        ) {
            // Glow circle
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f))
                    .blur(20.dp)
            )

            // Circular shadow with radial gradient
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.3f),
                                Color.Black.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Cloud icon
            Icon(
                imageVector = Icons.Default.Cloud,
                contentDescription = "Nextcloud",
                modifier = Modifier.size(80.dp),
                tint = Color.White
            )
        }

        Text(
            text = "Apps for Nextcloud",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Text(
            text = "Deck · Bookmarks · News · Notes",
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun LoginCardV2(
    loginFormState: LoginFormState,
    loginUiState: LoginUiState,
    onServerUrlChange: (String) -> Unit,
    onStartLoginFlow: () -> Unit,
    onToggleManualLogin: () -> Unit,
    onScanQr: () -> Unit
) {
    val isLoading = loginUiState is LoginUiState.Loading ||
            loginUiState is LoginUiState.CheckingServer ||
            loginFormState.isPolling

    // Gate Connect on the inline validator's verdict. Letting the user tap
    // through while Checking races the validator; letting them tap through on
    // an Invalid that retrying can't fix (not a Nextcloud, bad address) just
    // re-surfaces the same error. A retryable one (no network, timeout, 5xx)
    // stays tappable: Connect validates again (QA-A1-02).
    val inlineValidation = loginFormState.serverValidation
    val canConnect = loginFormState.serverUrl.isNotBlank() &&
            inlineValidation !is ServerValidationUiState.Checking &&
            !(inlineValidation is ServerValidationUiState.Invalid && !inlineValidation.retryable)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Card header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Connect to Server",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter your Nextcloud server address",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Server URL field
            StyledTextFieldV2(
                value = loginFormState.serverUrl,
                onValueChange = onServerUrlChange,
                placeholder = "e.g. cloud.yourdomain.com",
                leadingIcon = Icons.Default.Link,
                isError = loginFormState.urlError,
                errorMessage = if (loginFormState.urlError) "Please enter a valid server URL" else null,
                validationState = inlineValidation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = { onStartLoginFlow() }
                )
            )

            // AND-15: aviso, no error. El servidor va por http:// y hacia una dirección de
            // internet, así que la contraseña viaja legible. No bloquea el login: un servidor
            // casero sin certificado es decisión del usuario. En direcciones de red local esto
            // no aparece.
            if (loginFormState.insecureConnectionWarning) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "This connection isn't encrypted. Anyone on the network " +
                            "between you and the server can read your password and your data. " +
                            "Use https:// if your server supports it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Connect button
            Button(
                onClick = onStartLoginFlow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                enabled = canConnect && !isLoading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    // F28 (QA 2026-11-13): un gris fijo al 30 % sobre el fondo oscuro parecía un botón
                    // activo. Los valores de Material para «deshabilitado» se leen como tal en los
                    // dos temas.
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = if (canConnect) 8.dp else 0.dp
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    // F28: sin color propio, para que deshabilitado se vea apagado (contentColor del botón).
                    Text(
                        text = "Connect",
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null
                    )
                }
            }

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "or",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            // Login with credentials button
            OutlinedButton(
                onClick = onToggleManualLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "Login with Credentials")
            }

            // Login por QR. Sólo donde hay lector: en iOS esta pantalla no se usa (el login es
            // SwiftUI nativo) y el botón llevaría a una pantalla vacía.
            if (isQrLoginScannerAvailable()) {
                OutlinedButton(
                    onClick = onScanQr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Scan QR Code")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CredentialsBottomSheet(
    serverUrl: String,
    manualLoginState: ManualLoginState,
    loginUiState: LoginUiState,
    onManualUsernameChange: (String) -> Unit,
    onManualPasswordChange: (String) -> Unit,
    onRememberSessionChange: (Boolean) -> Unit,
    onManualLogin: () -> Unit,
    onDismiss: () -> Unit,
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
        onDismissRequest = onDismiss,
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
                    text = "Login with Credentials",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Enter your username and password for $serverUrl",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Username field
            StyledTextFieldV2(
                value = manualLoginState.username,
                onValueChange = onManualUsernameChange,
                placeholder = "Username",
                leadingIcon = Icons.Default.Person,
                contentType = ContentType.Username,
                isError = manualLoginState.usernameError != null,
                errorMessage = manualLoginState.usernameError,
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
            StyledTextFieldV2(
                value = manualLoginState.password,
                onValueChange = onManualPasswordChange,
                placeholder = "Password",
                leadingIcon = Icons.Default.Lock,
                contentType = ContentType.Password,
                isError = manualLoginState.passwordError != null,
                errorMessage = manualLoginState.passwordError,
                isPassword = true,
                passwordVisible = passwordVisible,
                onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = { onManualLogin() }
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
                    onCheckedChange = onRememberSessionChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Remember username and server",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Your password is never saved here — your device's " +
                            "password manager can store it",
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
                        text = loginUiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sign In button
            Button(
                onClick = onManualLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                enabled = canSignIn && !isLoading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    // F28 (QA 2026-11-13): un gris fijo al 30 % sobre el fondo oscuro parecía un botón
                    // activo. Los valores de Material para «deshabilitado» se leen como tal en los
                    // dos temas.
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
                    // F28: sin color propio, para que deshabilitado se vea apagado (contentColor del botón).
                    Text(
                        text = "Sign In",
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

@Composable
private fun StyledTextFieldV2(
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
     * Qué es este campo para el gestor de contraseñas del sistema. Sin esto Android no ofrece ni
     * guardar ni rellenar — que es lo que pasaba: la app no guarda la contraseña **a propósito**
     * (`COMMON-17`) pero tampoco dejaba que se ocupara quien debe. iOS ya lo hacía con sus
     * `textContentType`.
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
                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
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
                            contentDescription = "Server reachable",
                            tint = Color(0xFF2E7D32)
                        )
                    }
                }
                !isError && validationState is ServerValidationUiState.Invalid -> {
                    {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Server unreachable",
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
                // El de Material (onSurfaceVariant entero) casi no se distingue del texto escrito: el
                // ejemplo del servidor parecía un valor ya rellenado (prueba interna, 2026-11-11).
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
                        "Nextcloud ${validationState.version}"
                    } else {
                        "Nextcloud server detected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF2E7D32),
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                )
            }
            validationState is ServerValidationUiState.Invalid -> {
                Text(
                    text = validationState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun FooterSectionV2() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = Color.White.copy(alpha = 0.7f)
            )
            Text(
                text = "Your data stays on your server",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f)
            )
        }

        // `ABS-04`: estos dos botones eran `onClick = { /* TODO */ }` — se pintaban y no hacían
        // nada. Ahora cada uno sólo existe si hay URL que abrir (ver `AppLinks`); mientras no la
        // haya, no se pinta. El separador «·» sólo tiene sentido si están los dos.
        if (AppLinks.hasPrivacyPolicy || AppLinks.hasHelp) {
            val uriHandler = LocalUriHandler.current
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                // F28 (QA 2026-11-13): sin centrar en vertical, el «·» (un Text suelto) quedaba arriba
                // respecto a los dos TextButton, que son más altos.
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (AppLinks.hasPrivacyPolicy) {
                    TextButton(
                        onClick = { uriHandler.openUri(AppLinks.PRIVACY_POLICY) },
                        modifier = Modifier.testTag("login_privacy")
                    ) {
                        Text(
                            text = "Privacy Policy",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                if (AppLinks.hasPrivacyPolicy && AppLinks.hasHelp) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                if (AppLinks.hasHelp) {
                    TextButton(
                        onClick = { uriHandler.openUri(AppLinks.HELP) },
                        modifier = Modifier.testTag("login_help")
                    ) {
                        Text(
                            text = "Help",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

// ============== PREVIEWS ==============

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
private fun LoginScreenV2PreviewEmpty() {
    MaterialTheme {
        LoginScreenV2(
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
private fun LoginScreenV2PreviewWithUrl() {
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
@Preview
@Composable
private fun LoginScreenV2PreviewManualLogin() {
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
@Preview
@Composable
private fun LoginScreenV2PreviewLoading() {
    MaterialTheme {
        LoginScreenV2(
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
private fun LoginScreenV2PreviewError() {
    MaterialTheme {
        LoginScreenV2(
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



