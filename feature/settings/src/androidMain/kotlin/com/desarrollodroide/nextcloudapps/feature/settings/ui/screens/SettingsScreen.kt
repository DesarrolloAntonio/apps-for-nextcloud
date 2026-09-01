package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.feature.settings.ui.components.ThemeDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.brandTopWash

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.shouldNavigateToLogin) {
        if (state.shouldNavigateToLogin) {
            onNavigateToLogin()
        }
    }

    val platformActions = remember { PlatformActionsProvider.getPlatformActions() }

    val appVersion = remember {
        try {
            platformActions.getAppVersion()
        } catch (e: Exception) {
            "Unknown"
        }
    }

    val isDynamicColorSupported = remember {
        try {
            platformActions.isDynamicColorSupported()
        } catch (e: Exception) {
            false
        }
    }

    val isBlurSupported = remember {
        try {
            platformActions.isBlurSupported()
        } catch (e: Exception) {
            false
        }
    }

    SettingsContent(
        state = state,
        appVersion = appVersion,
        onThemeClick = { showThemeDialog = true },
        onLogoutClick = { showLogoutDialog = true },
        onBackPress = onBackClick,
        showBlurOption = isBlurSupported,
        onBlurEffectsChanged = viewModel::setUseBlurEffects
    )

    if (showThemeDialog) {
        ThemeDialog(
            currentThemeMode = state.themeMode,
            currentSeedColor = state.seedColor,
            useDynamicColors = state.useDynamicColors,
            showDynamicColorsOption = isDynamicColorSupported,
            onThemeModeChanged = viewModel::setThemeMode,
            onColorSelected = viewModel::setSeedColor,
            onDynamicColorsChanged = viewModel::setUseDynamicColors,
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showLogoutDialog) {
        LogoutConfirmationDialog(
            pendingOfflineChanges = state.pendingOfflineChanges,
            onConfirm = {
                showLogoutDialog = false
                viewModel.logout()
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    if (state.isLoading) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Logging out...") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CircularProgressIndicator()
                }
            },
            confirmButton = { }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    state: SettingsState,
    appVersion: String,
    onThemeClick: () -> Unit,
    showBlurOption: Boolean = false,
    onBlurEffectsChanged: (Boolean) -> Unit = {},
    onLogoutClick: () -> Unit,
    onBackPress: () -> Unit
) {
    val isLightTheme = !state.isDarkMode

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            // Same brand wash as the launcher Home so Settings reads as a
            // continuation of the same surface, not a separate page.
            .brandTopWash(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    FilledIconButton(
                        onClick = onBackPress,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 16.dp, bottom = 32.dp)
                ) {
                    Text(
                        text = "Customize your experience",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Manage your preferences and account",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Appearance Section
                SettingsSection(
                    title = "Appearance",
                    icon = Icons.Default.Palette,
                    isLightTheme = isLightTheme
                ) {
                    AppThemeCard(onClick = onThemeClick)
                    if (showBlurOption) {
                        BlurEffectsCard(
                            checked = state.useBlurEffects,
                            onCheckedChange = onBlurEffectsChanged
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Account Section
                SettingsSection(
                    title = "Account",
                    icon = Icons.Default.Person,
                    isLightTheme = isLightTheme
                ) {
                    // ABS-01: antes esta sección era SÓLO el botón de cerrar sesión.
                    if (state.username.isNotBlank()) {
                        // La URL del servidor y el usuario son justo lo que apetece copiar cuando
                        // algo falla; sin SelectionContainer no se pueden ni seleccionar.
                        SelectionContainer {
                            AccountCard(
                                displayName = state.displayName.ifBlank { state.username },
                                username = state.username,
                                serverUrl = state.serverUrl
                            )
                        }
                    }
                    LogoutCard(onClick = onLogoutClick)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // About Section
                SettingsSection(
                    title = "About",
                    icon = Icons.Default.Info,
                    isLightTheme = isLightTheme
                ) {
                    AboutCard(appVersion = appVersion)
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

@Composable
fun SettingsSection(
    title: String,
    icon: ImageVector,
    isLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (isLightTheme) 
                MaterialTheme.colorScheme.surface 
            else 
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            tonalElevation = if (isLightTheme) 4.dp else 2.dp
        ) {
            // Column y no el `content()` a pelo: dentro de un `Surface` dos tarjetas se
            // dibujaban UNA ENCIMA DE OTRA (visto al añadir el interruptor de AND-761).
            Column { content() }
        }
    }
}

/**
 * AND-761: interruptor para apagar el desenfoque de fondo de las barras.
 *
 * Se ofrece porque el efecto es caro —cada barra recaptura lo que hay debajo cada frame— y
 * en un móvil modesto se nota. Apagado, las barras se pintan opacas y todo lo demás sigue
 * igual. Sólo se enseña donde el efecto existe (Android 12+).
 */
@Composable
fun BlurEffectsCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onCheckedChange(!checked) },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.BlurOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.size(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Blurred bars",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (checked) {
                        "Top and bottom bars blur the content behind them"
                    } else {
                        "Bars are solid — lighter on the battery"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors()
            )
        }
    }
}

@Composable
fun AppThemeCard(
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "App Theme",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.size(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App Theme",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Customize colors and appearance",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun LogoutCard(
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Logout",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            Spacer(modifier = Modifier.size(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Logout",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Sign out from your Nextcloud account",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * `ABS-01` — con qué cuenta y contra qué servidor está trabajando la app.
 *
 * No es pulsable a propósito: es información, no un ajuste. El servidor se enseña **sin el
 * esquema** (`https://`) porque lo que el usuario reconoce es el host, y con la URL entera se
 * corta en pantallas estrechas justo por la parte que importa.
 */
@Composable
fun AccountCard(
    displayName: String,
    username: String,
    serverUrl: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .testTag("set_account"),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.size(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("set_account_user")
                )
                // Si el nombre visible ES el usuario, repetirlo debajo no aporta nada.
                if (!displayName.equals(username, ignoreCase = true)) {
                    Text(
                        text = username,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = serverUrl.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("set_account_server")
                )
            }
        }
    }
}

@Composable
fun AboutCard(
    appVersion: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "App Version",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.size(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Version",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = appVersion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun LogoutConfirmationDialog(
    pendingOfflineChanges: Int = 0,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = { 
            Text(
                text = "Logout",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = { 
            // COMMON-7: el logout borra las bases de datos locales. Si hay cambios hechos sin
            // red esperando a subir, se van con ellas y no hay forma de recuperarlos, así que se
            // dice cuántos son y qué hacer antes de seguir.
            Text(
                text = if (pendingOfflineChanges > 0) {
                    "You have $pendingOfflineChanges change(s) made offline that haven't reached " +
                        "the server yet. Logging out deletes them for good. Connect and let them " +
                        "sync first, or log out and lose them."
                } else {
                    "Are you sure you want to logout from Nextcloud? You will need to login " +
                        "again to access your apps."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm
            ) {
                Text(
                    if (pendingOfflineChanges > 0) "Log out and lose them" else "Logout",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text(
                    "Cancel",
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    )
}

// Estados de Ajustes que en la app dependen del servidor, del móvil o de haber trabajado sin red.

@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(
                serverUrl = "https://nube.example.ts.net:8086",
                username = "cityvillecuenta1",
                displayName = "Antonio"
            ),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}

// Con cambios sin sincronizar: el logout borra las bases locales, así que aquí hay que avisar.
@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentPendingChangesPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(
                serverUrl = "https://nube.example.ts.net:8086",
                username = "cityvillecuenta1",
                displayName = "Antonio",
                pendingOfflineChanges = 7
            ),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}

// Sesión aún sin cargar: la tarjeta de cuenta no debe aparecer a medias (ABS-01).
@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentNoSessionPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}

// Sólo en Android 12+: el interruptor del desenfoque de las barras (AND-761).
@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentWithBlurOptionPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(username = "antonio", serverUrl = "https://nube.example"),
            appVersion = "1.0.0",
            onThemeClick = {},
            showBlurOption = true,
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}
