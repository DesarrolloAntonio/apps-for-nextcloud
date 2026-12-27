package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.settings.ui.components.SettingsPage
import com.desarrollodroide.nextcloudapps.feature.settings.ui.models.SettingsState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsGroup
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.SettingsSectionHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.ShareTarget
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ScreenSizePreviews
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.AppLinks
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.desarrollodroide.nextcloudapps.settings.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the settings. */
data class SettingsActions(
    /** To the page of the theme. */
    val onThemeClick: () -> Unit,
    val onDarkThemeChange: (Boolean) -> Unit,
    val onBlurEffectsChange: (Boolean) -> Unit,
    val onShareTargetChange: (target: ShareTarget, isOn: Boolean) -> Unit,
    val onClearShareSuggestions: () -> Unit,
    val onLogoutClick: () -> Unit,
    val onReportProblem: () -> Unit,
    val onRateApp: () -> Unit,
    val onShareApp: () -> Unit
)

/**
 * Settings, laid out as **groups**: a single rounded surface per section with the rows inside separated by an indented
 * line. With only a handful of settings, a card for each one would be too many boxes competing.
 *
 * @param shareTargets the entries of the share sheet of the system, and whether they show. Empty, there is no section.
 */
@Composable
fun SettingsContent(
    state: SettingsState,
    appVersion: String,
    shareTargets: Map<ShareTarget, Boolean>,
    actions: SettingsActions,
    onBackClick: () -> Unit
) {
    SettingsPage(
        title = stringResource(UiR.string.common_settings),
        headline = stringResource(R.string.settings_customize_your_experience),
        description = stringResource(R.string.settings_manage_your_preferences_and_account),
        onBackClick = onBackClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 40.dp)
        ) {
            Appearance(state, actions)
            if (shareTargets.isNotEmpty()) SharingFromOtherApps(shareTargets, actions)
            Account(state, actions.onLogoutClick)
            About(appVersion, actions)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun Appearance(state: SettingsState, actions: SettingsActions) {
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
            onClick = actions.onThemeClick,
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
            onClick = { actions.onDarkThemeChange(!showsDark) },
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
            onClick = { actions.onBlurEffectsChange(!state.useBlurEffects) },
            toggled = state.useBlurEffects,
            showDivider = false,
            trailing = {
                Switch(checked = state.useBlurEffects, onCheckedChange = null)
            }
        )
    }
}

@Composable
private fun SharingFromOtherApps(shareTargets: Map<ShareTarget, Boolean>, actions: SettingsActions) {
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
                onClick = { actions.onShareTargetChange(target, !enabled) },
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
            onClick = actions.onClearShareSuggestions,
            showDivider = false
        )
    }
}

@Composable
private fun Account(state: SettingsState, onLogoutClick: () -> Unit) {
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
}

@Composable
private fun About(appVersion: String, actions: SettingsActions) {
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
                onClick = actions.onReportProblem,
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
            onClick = actions.onRateApp,
            showDivider = true
        )
        SettingsRow(
            icon = Icons.Default.Share,
            title = stringResource(R.string.settings_share_app),
            subtitle = stringResource(R.string.settings_send_the_google_play_link_to_someone),
            restShape = ExpressiveShape.Flower,
            pressShape = ExpressiveShape.Squircle,
            onClick = actions.onShareApp,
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

private val previewActions = SettingsActions(
    onThemeClick = {},
    onDarkThemeChange = {},
    onBlurEffectsChange = {},
    onShareTargetChange = { _, _ -> },
    onClearShareSuggestions = {},
    onLogoutClick = {},
    onReportProblem = {},
    onRateApp = {},
    onShareApp = {}
)

@Composable
private fun ContentPreview(
    state: SettingsState,
    appVersion: String = "1.0.0 (1)",
    shareTargets: Map<ShareTarget, Boolean> = emptyMap()
) {
    AppTheme { SettingsContent(state, appVersion, shareTargets, previewActions, onBackClick = {}) }
}

private val signedIn =
    SettingsState(serverUrl = "https://cloud.example.com:8086", username = "alice", displayName = "Alice")

@ThemePreviews
@Composable
private fun SettingsPreview() = ContentPreview(
    state = signedIn,
    appVersion = "1.0.0-DEBUG (1)",
    shareTargets = ShareTarget.entries.associateWith { it != ShareTarget.DECK }
)

/** The session has not loaded yet: the row of the account must not appear half-drawn. */
@ThemePreviews
@Composable
private fun SettingsWithoutSessionPreview() = ContentPreview(SettingsState())

@ScreenSizePreviews
@Composable
private fun SettingsSizesPreview() = ContentPreview(signedIn)
