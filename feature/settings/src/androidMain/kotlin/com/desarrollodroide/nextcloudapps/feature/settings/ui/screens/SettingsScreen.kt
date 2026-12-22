package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.settings.ui.models.SettingsState
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material.icons.filled.DarkMode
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
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.model.AppLinks
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.settings.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onNavigateToLogin: () -> Unit,
    /** *Appearance › Theme* leads to the `AppThemeScreen` screen. */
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

    // "Share from other apps": the state lives in the PackageManager (activity enabled or not), not
    // in the VM, which is shared with iOS where none of this exists.
    val context = LocalContext.current
    val appVersion = remember { appVersion(context) }
    var shareTargets by remember {
        mutableStateOf(ShareTarget.entries.associateWith { it.isEnabled(context) })
    }

    SettingsContent(
        state = state,
        appVersion = appVersion,
        onThemeClick = onNavigateToAppTheme,
        onLogoutClick = { showLogoutDialog = true },
        onBackPress = onBackClick,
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
            Toast.makeText(context, R.string.settings_share_suggestions_cleared, Toast.LENGTH_SHORT).show()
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
                viewModel.logout()
            },
            onDismiss = { showLogoutDialog = false }
        )
    }

    if (state.isLoading) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.settings_logging_out)) },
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
 * Settings, laid out as **groups**: a single rounded surface per section with the rows inside separated by an indented
 * line. With only a handful of settings, a card for each one would be too many boxes competing.
 *
 * The top bar is not a `TopAppBar`: it is one more row of the scrolling content, as in Home.
 */
@Composable
fun SettingsContent(
    state: SettingsState,
    appVersion: String,
    onThemeClick: () -> Unit,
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
                        contentDescription = stringResource(UiR.string.common_back),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = stringResource(UiR.string.common_settings),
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
                    text = stringResource(R.string.settings_customize_your_experience),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.8).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings_manage_your_preferences_and_account),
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
                SettingsSectionHeader(
                    icon = Icons.Default.Palette,
                    label = stringResource(R.string.settings_appearance)
                )
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Default.Palette,
                        title = stringResource(R.string.settings_app_theme),
                        subtitle = stringResource(R.string.settings_customize_colors_and_appearance),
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
                        title = stringResource(R.string.settings_dark_theme),
                        subtitle = when (state.themeMode) {
                            ThemeMode.AUTO -> stringResource(R.string.settings_follows_the_system)
                            ThemeMode.DARK -> stringResource(R.string.settings_on)
                            ThemeMode.LIGHT -> stringResource(R.string.settings_off)
                        },
                        restShape = ExpressiveShape.Cookie,
                        pressShape = ExpressiveShape.Clover,
                        onClick = { onDarkThemeChanged(!showsDark) },
                        toggled = showsDark,
                        trailing = {
                            // No onCheckedChange: the row handles the tap.
                            Switch(checked = showsDark, onCheckedChange = null)
                        }
                    )
                    SettingsRow(
                        icon = Icons.Default.BlurOn,
                        title = stringResource(R.string.settings_blurred_bars),
                        subtitle = if (state.useBlurEffects) {
                            stringResource(R.string.settings_top_and_bottom_bars_blur_the_content_behind)
                        } else {
                            stringResource(R.string.settings_bars_are_solid_lighter_on_the_battery)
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

                if (shareTargets.isNotEmpty()) {
                    SettingsSectionHeader(
                        icon = Icons.Default.Share,
                        label = stringResource(R.string.settings_share_from_other_apps)
                    )
                    SettingsGroup {
                        shareTargets.forEach { (target, enabled) ->
                            SettingsRow(
                                icon = when (target) {
                                    ShareTarget.BOOKMARKS -> Icons.Default.Bookmark
                                    ShareTarget.NOTES -> Icons.AutoMirrored.Filled.StickyNote2
                                    ShareTarget.DECK -> Icons.Default.ViewKanban
                                },
                                title = stringResource(target.label),
                                subtitle = stringResource(
                                    if (enabled) {
                                        R.string.settings_shown_in_the_share_menu
                                    } else {
                                        R.string.settings_hidden_from_the_share_menu
                                    }
                                ),
                                restShape = ExpressiveShape.Cookie,
                                pressShape = ExpressiveShape.Clover,
                                onClick = { onShareTargetChanged(target, !enabled) },
                                toggled = enabled,
                                trailing = { Switch(checked = enabled, onCheckedChange = null) }
                            )
                        }
                        SettingsRow(
                            icon = Icons.Default.ClearAll,
                            title = stringResource(R.string.settings_clear_share_suggestions),
                            subtitle = stringResource(R.string.settings_remove_the_last_places_you_shared_to_from),
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Burst,
                            onClick = onClearShareSuggestions,
                            showDivider = false
                        )
                    }
                }

                SettingsSectionHeader(icon = Icons.Default.Person, label = stringResource(R.string.settings_account))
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
                        title = stringResource(R.string.settings_logout),
                        subtitle = stringResource(R.string.settings_sign_out_from_your_nextcloud_account),
                        restShape = ExpressiveShape.Burst,
                        pressShape = ExpressiveShape.Clover,
                        onClick = onLogoutClick,
                        danger = true,
                        showDivider = false
                    )
                }

                SettingsSectionHeader(icon = Icons.Default.Info, label = stringResource(UiR.string.common_about))
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Default.Info,
                        title = stringResource(UiR.string.common_version),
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
                            title = stringResource(UiR.string.common_privacy_policy),
                            restShape = ExpressiveShape.Flower,
                            pressShape = ExpressiveShape.Squircle,
                            onClick = { openUrl(AppLinks.PRIVACY_POLICY) },
                            showDivider = true
                        )
                    }
                    if (AppLinks.hasHelp) {
                        SettingsRow(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            title = stringResource(UiR.string.common_help),
                            restShape = ExpressiveShape.Flower,
                            pressShape = ExpressiveShape.Squircle,
                            onClick = { openUrl(AppLinks.HELP) },
                            showDivider = true
                        )
                    }
                    if (AppLinks.hasSupportEmail) {
                        SettingsRow(
                            icon = Icons.Default.BugReport,
                            title = stringResource(R.string.settings_report_a_problem),
                            subtitle = stringResource(R.string.settings_opens_an_email_with_your_app_and_device),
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
                        title = stringResource(R.string.settings_rate_on_google_play),
                        subtitle = stringResource(R.string.settings_a_review_helps_other_nextcloud_users_find),
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = onRateApp,
                        showDivider = true
                    )
                    SettingsRow(
                        icon = Icons.Default.Share,
                        title = stringResource(R.string.settings_share_app),
                        subtitle = stringResource(R.string.settings_send_the_google_play_link_to_someone),
                        restShape = ExpressiveShape.Flower,
                        pressShape = ExpressiveShape.Squircle,
                        onClick = onShareApp,
                        showDivider = false
                    )
                }
                // Nextcloud's brand guidelines ask to make clear this is not their app. Same text as
                // iOS.
                Text(
                    text = stringResource(R.string.settings_disclaimer),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** "1.0.0 (7)" */
private fun appVersion(context: android.content.Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    return "${info.versionName} (${info.longVersionCode})"
}

/** Package of the Play release. Not `context.packageName`: the debug build has the `.debug` suffix. */
private const val PLAY_PACKAGE = "com.desarrollodroide.nextcloudapps"

private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$PLAY_PACKAGE"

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
            Toast.makeText(context, R.string.settings_no_app_found_to_open_google_play, Toast.LENGTH_SHORT).show()
        }
    }
}

/** *Share app*: the system share sheet with a line of text and the Play link. */
private fun shareApp(context: android.content.Context) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(UiR.string.common_apps_for_nextcloud))
        putExtra(
            Intent.EXTRA_TEXT,
            context.getString(R.string.settings_share_app_text, PLAY_STORE_URL)
        )
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.settings_share_app)))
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
            openUrl(AppLinks.HELP)
        } else {
            Toast.makeText(context, R.string.settings_no_email_app_found, Toast.LENGTH_SHORT).show()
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
                text = stringResource(R.string.settings_logout),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = { 
            // Logout deletes the local databases. If there are changes made offline waiting to be
            // uploaded, they go with them and cannot be recovered, so the dialog says how many there
            // are and what to do before continuing.
            Text(
                text = if (pendingOfflineChanges > 0) {
                    pluralStringResource(
                        R.plurals.settings_offline_changes_would_be_lost,
                        pendingOfflineChanges,
                        pendingOfflineChanges
                    )
                } else {
                    stringResource(R.string.settings_are_you_sure_you_want_to_logout_from)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm
            ) {
                Text(
                    if (pendingOfflineChanges > 0) {
                        pluralStringResource(R.plurals.settings_log_out_and_lose, pendingOfflineChanges)
                    } else {
                        stringResource(R.string.settings_logout)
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
                    stringResource(UiR.string.common_cancel),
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
            state = SettingsState(username = "alice", serverUrl = "https://nube.example"),
            appVersion = "1.0.0",
            onThemeClick = {},
            onLogoutClick = {},
            onBackPress = {}
        )
    }
}
