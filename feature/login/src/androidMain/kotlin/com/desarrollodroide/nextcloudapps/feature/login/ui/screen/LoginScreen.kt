package com.desarrollodroide.nextcloudapps.feature.login.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.model.ServerValidationUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.components.*
import com.desarrollodroide.nextcloudapps.feature.login.ui.navigation.LoginNavigator
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreenRoute(
    navigator: LoginNavigator,
    viewModel: LoginViewModel = koinInject()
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
        onDismissWebView = viewModel::dismissWebView,
        clearErrors = viewModel::clearErrors
    )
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
    onDismissWebView: () -> Unit,
    clearErrors: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val bottomSheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    LaunchedEffect(loginUiState) {
        when (loginUiState) {
            is LoginUiState.Success -> {
                onNavigateToHome()
            }
            is LoginUiState.Error -> {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = loginUiState.message,
                        duration = SnackbarDuration.Short
                    )
                }
                clearErrors()
            }
            is LoginUiState.WaitingForBrowserLogin -> {
                bottomSheetState.show()
            }
            else -> {
                if (bottomSheetState.isVisible) {
                    bottomSheetState.hide()
                }
            }
        }
    }
    
    if (loginUiState is LoginUiState.Success) {
        return
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        LoginFormContent(
            loginFormState = loginFormState,
            manualLoginState = manualLoginState,
            loginUiState = loginUiState,
            onServerUrlChange = onServerUrlChange,
            onStartLoginFlow = onStartLoginFlow,
            onToggleManualLogin = onToggleManualLogin,
            onManualUsernameChange = onManualUsernameChange,
            onManualPasswordChange = onManualPasswordChange,
            onRememberSessionChange = onRememberSessionChange,
            onManualLogin = onManualLogin
        )

        if (loginUiState is LoginUiState.CheckingServer) {
            LoadingDialog(
                isLoading = true,
                message = "Connecting to server..."
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
    
    if (loginUiState is LoginUiState.WaitingForBrowserLogin) {
        ModalBottomSheet(
            onDismissRequest = onDismissWebView,
            sheetState = bottomSheetState,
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
fun LoginFormContent(
    loginFormState: LoginFormState,
    manualLoginState: ManualLoginState,
    loginUiState: LoginUiState,
    onServerUrlChange: (String) -> Unit,
    onStartLoginFlow: () -> Unit,
    onToggleManualLogin: () -> Unit,
    onManualUsernameChange: (String) -> Unit,
    onManualPasswordChange: (String) -> Unit,
    onRememberSessionChange: (Boolean) -> Unit,
    onManualLogin: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val backgroundPrimary = getAdjustedPrimary()
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundPrimary)
    ) {
        BubbleBackground(Modifier.fillMaxWidth(), maxHeightFactor = 0.45f)

        Column(
            modifier = Modifier
                .background(Color.Transparent)
                .fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            // Nextcloud branding
            Text(
                modifier = Modifier.padding(horizontal = 30.dp),
                text = "Welcome to Nextcloud",
                style = MaterialTheme.typography.headlineMedium,
                color = colorScheme.onPrimary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Your data, your rules",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onPrimary,
                modifier = Modifier
                    .padding(bottom = 24.dp)
                    .padding(horizontal = 30.dp)
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(
                    topStart = 40.dp,
                    topEnd = 40.dp,
                    bottomStart = 0.dp,
                    bottomEnd = 0.dp
                ),
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = "Connect to Server",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    Text(
                        text = "Enter your Nextcloud server address",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    ServerUrlTextField(
                        serverUrl = loginFormState.serverUrl,
                        serverErrorState = loginFormState.urlError,
                        validationState = loginFormState.serverValidation,
                        onValueChange = onServerUrlChange,
                        onClick = { }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Disable Connect while we're probing the server inline
                    // (Checking) or have already told the user it's broken
                    // (Invalid). Letting them tap through a known-bad URL
                    // just to re-surface the same error is noise.
                    val inlineValidation = loginFormState.serverValidation
                    val connectEnabled = loginFormState.serverUrl.isNotBlank() &&
                        !loginFormState.isPolling &&
                        loginUiState !is LoginUiState.CheckingServer &&
                        inlineValidation !is ServerValidationUiState.Checking &&
                        inlineValidation !is ServerValidationUiState.Invalid

                    Button(
                        onClick = onStartLoginFlow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        enabled = connectEnabled,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Connect",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    TextButton(
                        onClick = onToggleManualLogin,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (manualLoginState.isVisible) "Hide Manual Login" else "Login with User and Password",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    
                    if (manualLoginState.isVisible) {
                        ManualLoginForm(
                            username = manualLoginState.username,
                            password = manualLoginState.password,
                            usernameError = manualLoginState.usernameError,
                            passwordError = manualLoginState.passwordError,
                            rememberSession = manualLoginState.rememberSession,
                            onUsernameChange = onManualUsernameChange,
                            onPasswordChange = onManualPasswordChange,
                            onRememberSessionChange = onRememberSessionChange,
                            onLoginClick = onManualLogin
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .padding(bottom = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(buildAnnotatedString {
                            append("Learn more about Nextcloud at ")
                            withLink(LinkAnnotation.Url(url = "https://nextcloud.com")) {
                                withStyle(style = SpanStyle(textDecoration = TextDecoration.Underline)) {
                                    append("nextcloud.com")
                                }
                            }
                        })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginWebViewSheet(
    url: String,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        TopAppBar(
            title = { Text("Login to Nextcloud") },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            )
        )

        // QA-A1-12: la barra de progreso no se quitaba nunca y `onError` estaba vacío, así que sin
        // red la página se quedaba como estaba y tocar «Log in» no hacía NADA, sin decir por qué.
        var cargando by remember { mutableStateOf(true) }
        var errorCarga by remember { mutableStateOf<String?>(null) }
        var reintento by remember { mutableStateOf(0) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 16.dp)
        ) {
            LoginWebView(
                url = url,
                modifier = Modifier.fillMaxSize(),
                onPageStarted = { cargando = true; errorCarga = null },
                onPageFinished = { cargando = false },
                onError = { error ->
                    cargando = false
                    errorCarga = error
                },
                reloadSignal = reintento
            )

            if (cargando) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            errorCarga?.let { mensaje ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Couldn't load the login page. Check your connection.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            // El código crudo del WebView ayuda a diagnosticar (certificado,
                            // DNS…), pero en pequeño: el mensaje de arriba es el que se lee.
                            Text(
                                text = mensaje,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f),
                            )
                        }
                        TextButton(onClick = { errorCarga = null; cargando = true; reintento++ }) {
                            Text("Try again")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun getAdjustedPrimary(): Color {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = isSystemInDarkTheme()

    return if (isDarkTheme) {
        colorScheme.primary.copy(
            red = colorScheme.primary.red * 0.6f,
            green = colorScheme.primary.green * 0.6f,
            blue = colorScheme.primary.blue * 0.6f
        )
    } else {
        colorScheme.primary
    }
}

@Composable
fun BubbleBackground(
    modifier: Modifier = Modifier,
    maxHeightFactor: Float = 0.5f
) {
    val colorScheme = MaterialTheme.colorScheme

    val lighterPrimary = lerp(colorScheme.primary, Color.White, 0.3f)
    val lighterSecondary = lerp(colorScheme.secondary, Color.White, 0.3f)
    val lighterTertiary = lerp(colorScheme.tertiary, Color.White, 0.3f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height * maxHeightFactor

        drawCircle(
            color = lighterPrimary.copy(alpha = 0.6f),
            radius = width * 0.25f,
            center = Offset(x = width * 0.2f, y = height * 0.2f)
        )
        drawCircle(
            color = lighterPrimary.copy(alpha = 0.2f),
            radius = width * 0.3f,
            center = Offset(x = width * 0.2f, y = height * 0.2f)
        )

        drawCircle(
            color = lighterSecondary.copy(alpha = 0.5f),
            radius = width * 0.2f,
            center = Offset(x = width * 0.8f, y = height * 0.15f)
        )
        drawCircle(
            color = lighterSecondary.copy(alpha = 0.2f),
            radius = width * 0.25f,
            center = Offset(x = width * 0.8f, y = height * 0.15f)
        )

        drawCircle(
            color = lighterTertiary.copy(alpha = 0.4f),
            radius = width * 0.18f,
            center = Offset(x = width * 0.5f, y = height * 0.35f)
        )
        drawCircle(
            color = lighterTertiary.copy(alpha = 0.15f),
            radius = width * 0.22f,
            center = Offset(x = width * 0.5f, y = height * 0.35f)
        )
    }
}
