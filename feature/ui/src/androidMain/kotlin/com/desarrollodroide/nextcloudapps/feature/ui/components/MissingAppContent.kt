package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R
import kotlinx.coroutines.delay

/**
 * The whole screen of an app of the server that is not there: what to do about it, instead of the error of a request.
 *
 * @param storeId how the app is called in the app store of Nextcloud.
 */
@Composable
fun MissingAppContent(
    appName: String,
    storeId: String,
    icon: ImageVector,
    accent: ExpressiveAccent,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    UnavailableContent(
        appName = appName,
        icon = icon,
        accent = accent,
        title = stringResource(R.string.common_app_missing, appName),
        text = stringResource(R.string.common_app_missing_text, appName),
        isChecking = isChecking,
        onCheckAgain = onCheckAgain,
        onBackClick = onBackClick,
        testTag = "${storeId}_unavailable",
        storeText = stringResource(R.string.common_app_missing_store, appName),
        onOpenStore = { context.openOutside("$APP_STORE$storeId".toUri()) }
    )
}

/**
 * Whether to say that the app is missing. While the server is asked again it is still said: the error goes away then, and
 * the screen would go through an empty list. If it was already missing when the screen opens, it is asked again.
 */
@Composable
fun rememberAppMissing(isMissing: Boolean, isChecking: Boolean, onCheckAgain: () -> Unit): Boolean {
    var isTold by remember { mutableStateOf(isMissing) }
    LaunchedEffect(Unit) { if (isTold) onCheckAgain() }
    LaunchedEffect(isMissing, isChecking) {
        if (isMissing) {
            isTold = true
        } else if (!isChecking) {
            // The error goes away a moment before the load starts.
            delay(LOAD_STARTS_IN)
            isTold = false
        }
    }
    return isMissing || isTold
}

private const val APP_STORE = "https://apps.nextcloud.com/apps/"
private const val LOAD_STARTS_IN = 300L

@ThemePreviews
@Composable
private fun MissingAppContentPreview() = AppTheme {
    MissingAppContent("Deck", "deck", Icons.Filled.ViewKanban, ExpressiveAccent.Coral, isChecking = false, {}, {})
}
