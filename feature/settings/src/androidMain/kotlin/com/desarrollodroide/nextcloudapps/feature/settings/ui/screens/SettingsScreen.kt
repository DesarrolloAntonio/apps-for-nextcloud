package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.isEnabled
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.removeShareShortcuts
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.setEnabled
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.ThemeMode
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
        shareTargets = shareTargets,
        actions = SettingsActions(
            onThemeClick = onNavigateToAppTheme,
            onDarkThemeChange = { dark -> viewModel.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) },
            onBlurEffectsChange = viewModel::setUseBlurEffects,
            onShareTargetChange = { target, isOn ->
                target.setEnabled(context, isOn)
                shareTargets = shareTargets + (target to isOn)
            },
            onClearShareSuggestions = {
                removeShareShortcuts(context)
                Toast.makeText(context, R.string.settings_share_suggestions_cleared, Toast.LENGTH_SHORT).show()
            },
            onLogoutClick = { showLogoutDialog = true },
            onReportProblem = { openReportProblemEmail(context, appVersion) },
            onRateApp = { openPlayStoreListing(context) },
            onShareApp = { shareApp(context) }
        ),
        onBackClick = onBackClick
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

    if (state.isLoading) LoggingOutDialog()
}

@Composable
private fun LoggingOutDialog() {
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

/** "1.0.0 (7)" */
private fun appVersion(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    return "${info.versionName} (${info.longVersionCode})"
}

@Composable
private fun LogoutConfirmationDialog(pendingOfflineChanges: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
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

@ThemePreviews
@Composable
private fun LogoutPreview() {
    AppTheme { LogoutConfirmationDialog(pendingOfflineChanges = 0, onConfirm = {}, onDismiss = {}) }
}

/** Logging out deletes what is on the device, and with it what the server does not have yet. */
@ThemePreviews
@Composable
private fun LogoutLosingChangesPreview() {
    AppTheme { LogoutConfirmationDialog(pendingOfflineChanges = 7, onConfirm = {}, onDismiss = {}) }
}
