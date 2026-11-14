package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.ui.platform.LocalContext
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.isEnabled
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.removeShareShortcuts
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.setEnabled
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.ui.platform.LocalUriHandler
import com.desarrollodroide.nextcloudapps.model.AppLinks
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.common.utils.countOf

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onNavigateToLogin: () -> Unit,
    /** *Appearance › Theme* ya no abre un diálogo: lleva a la pantalla `AppThemeScreen`. */
    onNavigateToAppTheme: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    // Saveable: girar recrea la Activity y el diálogo se cerraba solo (QA-A1-08).
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.shouldNavigateToLogin) {
        if (state.shouldNavigateToLogin) {
            viewModel.onNavigatedToLogin()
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

    // «Share from other apps»: el estado vive en el PackageManager (actividad habilitada o no), no
    // en el VM, que es compartido con iOS y allí no hay nada de esto.
    val context = LocalContext.current
    var shareTargets by remember {
        mutableStateOf(ShareTarget.entries.associateWith { it.isEnabled(context) })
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
        onThemeClick = onNavigateToAppTheme,
        onLogoutClick = { showLogoutDialog = true },
        onBackPress = onBackClick,
        showBlurOption = isBlurSupported,
        onBlurEffectsChanged = viewModel::setUseBlurEffects,
        onDarkThemeChanged = { dark ->
            viewModel.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
        },
        shareTargets = shareTargets,
        onShareTargetChanged = { target, enabled ->
            target.setEnabled(context, enabled)
            shareTargets = shareTargets + (target to enabled)
        },
        onClearShareSuggestions = {
            removeShareShortcuts(context)
            Toast.makeText(context, "Share suggestions cleared", Toast.LENGTH_SHORT).show()
        },
        onReportProblem = { openReportProblemEmail(context, appVersion) },
        onRateApp = { openPlayStoreListing(context) },
        onShareApp = { shareApp(context) }
    )

    if (showLogoutDialog) {
        LogoutConfirmationDialog(
            pendingOfflineChanges = state.pendingOfflineChanges,
            onConfirm = {
                showLogoutDialog = false
                // Los atajos de Direct Share apuntan a tableros y carpetas de esta cuenta.
                removeShareShortcuts(context)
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

/**
 * Ajustes, rediseñado con el lienzo de Claude Design («Nextcloud apps Android», *05 — Settings*).
 *
 * Cambia de tarjetas sueltas a **grupos**: una sola superficie redondeada por sección con las
 * filas dentro separadas por una línea sangrada. Con seis ajustes contados, seis tarjetas con
 * sombra eran seis cajas compitiendo; agrupadas se leen como tres bloques.
 *
 * La barra superior deja de ser un `TopAppBar` y pasa a ser una fila más del contenido que
 * scrollea, igual que en Home.
 */
@Composable
fun SettingsContent(
    state: SettingsState,
    appVersion: String,
    onThemeClick: () -> Unit,
    showBlurOption: Boolean = false,
    onBlurEffectsChanged: (Boolean) -> Unit = {},
    onDarkThemeChanged: (Boolean) -> Unit = {},
    /** Las tres entradas de la hoja de compartir del sistema y si salen. Vacío = sin sección. */
    shareTargets: Map<ShareTarget, Boolean> = emptyMap(),
    onShareTargetChanged: (ShareTarget, Boolean) -> Unit = { _, _ -> },
    onClearShareSuggestions: () -> Unit = {},
    onReportProblem: () -> Unit = {},
    onRateApp: () -> Unit = {},
    onShareApp: () -> Unit = {},
    onLogoutClick: () -> Unit,
    onBackPress: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackPress, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Settings",
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 24.dp)
            ) {
                Text(
                    text = "Customize your experience",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Manage your preferences and account",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 40.dp)
            ) {
                SettingsSectionHeader(icon = Icons.Default.Palette, label = "Appearance")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Default.Palette,
                        title = "App Theme",
                        subtitle = "Customize colors and appearance",
                        restShape = ExpressiveShape.Clover,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = onThemeClick,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    // El lienzo dibuja un interruptor de dos estados, pero el ajuste real tiene
                    // tres (AUTO/LIGHT/DARK). El interruptor refleja si AHORA se ve oscuro y al
                    // tocarlo fija LIGHT o DARK explícitamente; AUTO se sigue eligiendo desde el
                    // diálogo de App Theme, y el subtítulo lo dice para que el interruptor no
                    // aparente ser toda la verdad.
                    //
                    // «Ahora» incluye AUTO: el VM sólo sabe el modo guardado, así que en AUTO con
                    // el sistema en oscuro el interruptor salía OFF con la app oscura (QA-A1-06).
                    val showsDark = when (state.themeMode) {
                        ThemeMode.DARK -> true
                        ThemeMode.LIGHT -> false
                        ThemeMode.AUTO -> isSystemInDarkTheme()
                    }
                    SettingsRow(
                        icon = Icons.Default.DarkMode,
                        title = "Dark theme",
                        subtitle = when (state.themeMode) {
                            ThemeMode.AUTO -> "Follows the system"
                            ThemeMode.DARK -> "On"
                            ThemeMode.LIGHT -> "Off"
                        },
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onDarkThemeChanged(!showsDark) },
                        toggled = showsDark,
                        showDivider = showBlurOption,
                        trailing = {
                            // Sin onCheckedChange: el toque lo lleva la fila (QA-A1-07).
                            Switch(checked = showsDark, onCheckedChange = null)
                        }
                    )
                    if (showBlurOption) {
                        SettingsRow(
                            icon = Icons.Default.BlurOn,
                            title = "Blurred bars",
                            subtitle = if (state.useBlurEffects) {
                                "Top and bottom bars blur the content behind them"
                            } else {
                                "Bars are solid — lighter on the battery"
                            },
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Burst,
                            onClick = { onBlurEffectsChanged(!state.useBlurEffects) },
                            toggled = state.useBlurEffects,
                            showDivider = false,
                            trailing = {
                                Switch(checked = state.useBlurEffects, onCheckedChange = null)
                            }
                        )
                    }
                }

                if (shareTargets.isNotEmpty()) {
                    SettingsSectionHeader(icon = Icons.Default.Share, label = "Share from other apps")
                    SettingsGroup {
                        shareTargets.forEach { (target, enabled) ->
                            SettingsRow(
                                icon = when (target) {
                                    ShareTarget.BOOKMARKS -> Icons.Default.Bookmark
                                    ShareTarget.NOTES -> Icons.AutoMirrored.Filled.StickyNote2
                                    ShareTarget.DECK -> Icons.Default.ViewKanban
                                },
                                title = target.label,
                                subtitle = if (enabled) "Shown in the share menu" else "Hidden from the share menu",
                                restShape = ExpressiveShape.Cookie,
                                pressShape = ExpressiveShape.Clover,
                                onClick = { onShareTargetChanged(target, !enabled) },
                                toggled = enabled,
                                trailing = { Switch(checked = enabled, onCheckedChange = null) }
                            )
                        }
                        SettingsRow(
                            icon = Icons.Default.ClearAll,
                            title = "Clear share suggestions",
                            subtitle = "Remove the last places you shared to from the top of the share menu",
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Burst,
                            onClick = onClearShareSuggestions,
                            showDivider = false
                        )
                    }
                }

                SettingsSectionHeader(icon = Icons.Default.Person, label = "Account")
                SettingsGroup {
                    // ABS-01: antes esta sección era SÓLO el botón de cerrar sesión.
                    if (state.username.isNotBlank()) {
                        // La URL del servidor y el usuario son justo lo que apetece copiar cuando
                        // algo falla; sin SelectionContainer no se pueden ni seleccionar.
                        //
                        // El lienzo le pone un chevron, pero no hay pantalla de detalle de cuenta
                        // a la que llevar: sin destino, el chevron sólo promete algo que no pasa.
                        SelectionContainer {
                            SettingsRow(
                                modifier = Modifier.testTag("set_account"),
                                icon = Icons.Default.Person,
                                title = state.displayName.ifBlank { state.username },
                                titleTestTag = "set_account_user",
                                subtitle = state.serverUrl
                                    .removePrefix("https://")
                                    .removePrefix("http://"),
                                subtitleTestTag = "set_account_server",
                                restShape = ExpressiveShape.Cookie,
                                pressShape = ExpressiveShape.Clover
                            )
                        }
                    }
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        title = "Logout",
                        subtitle = "Sign out from your Nextcloud account",
                        restShape = ExpressiveShape.Burst,
                        pressShape = ExpressiveShape.Clover,
                        onClick = onLogoutClick,
                        danger = true,
                        showDivider = false
                    )
                }

                SettingsSectionHeader(icon = Icons.Default.Info, label = "About")
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Default.Info,
                        title = "Version",
                        subtitle = appVersion,
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Squircle,
                        // «Rate» y «Share» van siempre detrás, así que esta fila ya nunca es la última.
                        showDivider = true,
                        trailing = if (appVersion.contains("DEBUG", ignoreCase = true)) {
                            {
                                Text(
                                    text = "DEBUG",
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        } else {
                            null
                        }
                    )
                    // ABS-01: Ajustes no enlazaba la política de privacidad ni la ayuda, que Play
                    // pide accesibles desde la app. Las mismas URL que el login (`AppLinks`).
                    if (AppLinks.hasPrivacyPolicy) {
                        SettingsRow(
                            icon = Icons.Default.Policy,
                            title = "Privacy Policy",
                            restShape = ExpressiveShape.Flower,
                            pressShape = ExpressiveShape.Squircle,
                            onClick = { uriHandler.openUri(AppLinks.PRIVACY_POLICY) },
                            showDivider = true
                        )
                    }
                    if (AppLinks.hasHelp) {
                        SettingsRow(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            title = "Help",
                            restShape = ExpressiveShape.Flower,
                            pressShape = ExpressiveShape.Squircle,
                            onClick = { uriHandler.openUri(AppLinks.HELP) },
                            showDivider = true
                        )
                    }
                    if (AppLinks.hasSupportEmail) {
                        SettingsRow(
                            icon = Icons.Default.BugReport,
                            title = "Report a problem",
                            subtitle = "Opens an email with your app and device version",
                            restShape = ExpressiveShape.Flower,
                            pressShape = ExpressiveShape.Squircle,
                            onClick = onReportProblem,
                            showDivider = true
                        )
                    }
                    // Valorar y recomendar: las valoraciones son lo que más pesa en el ranking de
                    // Play, y hasta ahora la app no lo pedía en ningún sitio (PROMOTION_PLAN §4, 0.5).
                    SettingsRow(
                        icon = Icons.Default.Star,
                        title = "Rate on Google Play",
                        subtitle = "A review helps other Nextcloud users find the app",
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = onRateApp,
                        showDivider = true
                    )
                    SettingsRow(
                        icon = Icons.Default.Share,
                        title = "Share app",
                        subtitle = "Send the Google Play link to someone",
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = onShareApp,
                        showDivider = false
                    )
                }
                // La guía de marca de Nextcloud pide dejar claro que no es su app; hasta ahora el
                // aviso sólo estaba en la ficha de Play (PROMOTION_PLAN §2 D1). Mismo texto que iOS.
                Text(
                    text = APP_DISCLAIMER,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** Paquete de la versión de Play. No `context.packageName`: el build debug lleva el sufijo `.debug`. */
private const val PLAY_PACKAGE = "com.desarrollodroide.nextcloudapps"

private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$PLAY_PACKAGE"

private const val APP_DISCLAIMER = "Apps for Nextcloud is an independent app, not affiliated with or " +
    "endorsed by Nextcloud GmbH. Nextcloud is a trademark of Nextcloud GmbH."

/**
 * *Rate on Google Play*: la ficha en la app de Play (`market://`) y, si no hay Play Store (un móvil
 * sin servicios de Google), la misma ficha en el navegador.
 */
private fun openPlayStoreListing(context: android.content.Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PLAY_PACKAGE")))
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app found to open Google Play", Toast.LENGTH_SHORT).show()
        }
    }
}

/** *Share app*: la hoja de compartir del sistema con una línea de texto y el enlace de Play. */
private fun shareApp(context: android.content.Context) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Apps for Nextcloud")
        putExtra(
            Intent.EXTRA_TEXT,
            "Deck, Notes, News and Bookmarks for your Nextcloud, in one app: $PLAY_STORE_URL"
        )
    }
    context.startActivity(Intent.createChooser(send, "Share app"))
}

/**
 * *Report a problem*: abre el cliente de correo con el `mailto:` de [AppLinks.reportProblemMailto].
 * Sin cliente de correo (raro, pero pasa en tablets sin cuenta) cae a la ayuda, que tiene el mismo
 * correo escrito, en vez de no hacer nada.
 */
private fun openReportProblemEmail(context: android.content.Context, appVersion: String) {
    val mailto = AppLinks.reportProblemMailto(
        appVersion = appVersion,
        os = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        device = "${Build.MANUFACTURER} ${Build.MODEL}"
    )
    try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(mailto)))
    } catch (e: ActivityNotFoundException) {
        if (AppLinks.hasHelp) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.HELP)))
        } else {
            Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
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
                text = if (pendingOfflineChanges == 1) {
                    "You have 1 change made offline that hasn't reached the server yet. Logging out " +
                        "deletes it for good. Connect and let it sync first, or log out and lose it."
                } else if (pendingOfflineChanges > 1) {
                    "You have ${countOf(pendingOfflineChanges, "change")} made offline that haven't reached " +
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
                    when {
                        pendingOfflineChanges == 1 -> "Log out and lose it"
                        pendingOfflineChanges > 1 -> "Log out and lose them"
                        else -> "Logout"
                    },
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
