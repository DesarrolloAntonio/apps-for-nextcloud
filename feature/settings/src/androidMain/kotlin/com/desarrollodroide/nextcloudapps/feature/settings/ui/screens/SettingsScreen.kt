package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.core.net.toUri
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
    /** *Appearance › Theme* no longer opens a dialog: it leads to the `AppThemeScreen` screen. */
    onNavigateToAppTheme: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    // Saveable: rotating recreates the Activity and the dialog would otherwise close by itself.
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

    // "Share from other apps": the state lives in the PackageManager (activity enabled or not), not
    // in the VM, which is shared with iOS where none of this exists.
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
                // Direct Share shortcuts point to boards and folders of this account.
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
 * Settings, laid out as **groups** instead of loose cards: a single rounded surface per section
 * with the rows inside separated by an indented line. With only a handful of settings, six cards
 * with shadows were six boxes competing; grouped, they read as three blocks.
 *
 * The top bar is not a `TopAppBar`: it is one more row of the scrolling content, as in Home.
 */
@Composable
fun SettingsContent(
    state: SettingsState,
    appVersion: String,
    onThemeClick: () -> Unit,
    showBlurOption: Boolean = false,
    onBlurEffectsChanged: (Boolean) -> Unit = {},
    onDarkThemeChanged: (Boolean) -> Unit = {},
    /** The three entries of the system share sheet and whether they show. Empty = no section. */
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
                    // The design shows a two-state switch, but the real setting has three
                    // (AUTO/LIGHT/DARK). The switch reflects whether the app NOW looks dark and
                    // tapping it sets LIGHT or DARK explicitly; AUTO is still chosen from the App
                    // Theme screen, and the subtitle says so, so the switch does not appear to be
                    // the whole truth.
                    //
                    // "Now" includes AUTO: the VM only knows the stored mode, so in AUTO with the
                    // system in dark mode the switch would show OFF while the app is dark.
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
                            // No onCheckedChange: the row handles the tap.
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
                    if (state.username.isNotBlank()) {
                        // The server URL and the username are exactly what one wants to copy when
                        // something fails; without SelectionContainer they cannot even be selected.
                        //
                        // The design adds a chevron, but there is no account detail screen to go
                        // to: without a destination, the chevron only promises something that
                        // does not happen.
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
                        // "Rate" and "Share" always come after, so this row is never the last one.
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
                    // Settings links the privacy policy and the help, which Play requires to be
                    // reachable from the app. Same URLs as the login screen (`AppLinks`).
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
                    // Rate and recommend: ratings weigh the most in the Play ranking, so the app
                    // should ask for them somewhere.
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
                // Nextcloud's brand guidelines ask to make clear this is not their app. Same text as
                // iOS.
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

/** Package of the Play release. Not `context.packageName`: the debug build has the `.debug` suffix. */
private const val PLAY_PACKAGE = "com.desarrollodroide.nextcloudapps"

private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$PLAY_PACKAGE"

private const val APP_DISCLAIMER = "Apps for Nextcloud is an independent app, not affiliated with or " +
    "endorsed by Nextcloud GmbH. Nextcloud is a trademark of Nextcloud GmbH."

/**
 * *Rate on Google Play*: the listing in the Play app (`market://`) and, if there is no Play Store
 * (a phone without Google services), the same listing in the browser.
 */
private fun openPlayStoreListing(context: android.content.Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$PLAY_PACKAGE".toUri()))
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, PLAY_STORE_URL.toUri()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app found to open Google Play", Toast.LENGTH_SHORT).show()
        }
    }
}

/** *Share app*: the system share sheet with a line of text and the Play link. */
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
 * *Report a problem*: opens the mail client with the `mailto:` from [AppLinks.reportProblemMailto].
 * Without a mail client (rare, but it happens on tablets without an account) it falls back to the
 * help page, which has the same address written out, instead of doing nothing.
 */
private fun openReportProblemEmail(context: android.content.Context, appVersion: String) {
    val mailto = AppLinks.reportProblemMailto(
        appVersion = appVersion,
        os = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        device = "${Build.MANUFACTURER} ${Build.MODEL}"
    )
    try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, mailto.toUri()))
    } catch (e: ActivityNotFoundException) {
        if (AppLinks.hasHelp) {
            context.startActivity(Intent(Intent.ACTION_VIEW, AppLinks.HELP.toUri()))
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
            // Logout deletes the local databases. If there are changes made offline waiting to be
            // uploaded, they go with them and cannot be recovered, so the dialog says how many there
            // are and what to do before continuing.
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

// Settings states that depend on the server, on the device or on having worked offline.

@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(
                serverUrl = "https://cloud.example.com:8086",
                username = "alice",
                displayName = "Alice"
            ),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}

// With unsynced changes: logout deletes the local databases, so the user must be warned.
@Preview(device = "spec:width=411dp,height=891dp,dpi=420")
@Composable
fun SettingsContentPendingChangesPreview() {
    MaterialTheme {
        SettingsContent(
            state = SettingsState(
                serverUrl = "https://cloud.example.com:8086",
                username = "alice",
                displayName = "Alice",
                pendingOfflineChanges = 7
            ),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}

// Session not loaded yet: the account card must not appear half-drawn.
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

// Android 12+ only: the switch for the bars' blur.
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
