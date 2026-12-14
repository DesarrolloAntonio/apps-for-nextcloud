package com.desarrollodroide.nextcloudapps.feature.settings.ui.screens

import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode

/**
 * State of the Settings screen.
 *
 * It lives in commonMain and NOT in androidMain with the rest of the screen because **Swift
 * consumes it** (`iosApp/Core/Auth/AuthManager.swift`). The folder is called `ui/` but there is no
 * Compose here: it is part of what the two platforms share.
 */
data class SettingsState(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val isDarkMode: Boolean = false,
    val useDynamicColors: Boolean = true,
    val seedColor: Int? = null,
    /** Background blur on the bars (Android 12+ only). */
    val useBlurEffects: Boolean = true,
    val isLoading: Boolean = false,
    val shouldNavigateToLogin: Boolean = false,
    /**
     * Which server and which user you are connected as.
     *
     * Without these, the *Account* section would be **only** the sign-out button: the app would not
     * say which account it is working with, on Android or iOS. Empty = the session has not loaded
     * yet (or there is none).
     */
    val serverUrl: String = "",
    val username: String = "",
    val displayName: String = "",
    /**
     * Changes made offline that have not reached the server yet (Deck + Notes + Bookmarks).
     * Logout deletes the local databases, so these are lost: the user must be warned.
     */
    val pendingOfflineChanges: Int = 0
)
