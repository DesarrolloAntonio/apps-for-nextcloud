package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.UnavailableContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.tripbook.R

/** Why the server cannot be used, and what to do about it. */
@Composable
fun TripbookUnavailableContent(
    availability: TripbookAvailability,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val (title, text) = when (availability) {
        TripbookAvailability.SERVER_TOO_OLD -> R.string.tripbook_server_too_old to R.string.tripbook_server_too_old_text
        TripbookAvailability.APP_TOO_OLD -> R.string.tripbook_app_too_old to R.string.tripbook_app_too_old_text
        else -> R.string.tripbook_not_installed to R.string.tripbook_not_installed_text
    }
    UnavailableContent(
        appName = stringResource(R.string.tripbook_title),
        icon = Icons.Filled.Luggage,
        accent = ExpressiveAccent.Rose,
        title = stringResource(title),
        text = stringResource(text),
        isChecking = isChecking,
        onCheckAgain = onCheckAgain,
        onBackClick = onBackClick,
        testTag = "tb_unavailable",
        storeText = stringResource(R.string.tripbook_see_in_app_store)
            .takeIf { availability != TripbookAvailability.APP_TOO_OLD },
        onOpenStore = { context.openOutside(APP_STORE.toUri()) }
    )
}

private const val APP_STORE = "https://apps.nextcloud.com/apps/tripbook"

@ThemePreviews
@Composable
private fun UnavailableContentPreview() = AppTheme {
    TripbookUnavailableContent(TripbookAvailability.NOT_INSTALLED, isChecking = false, onCheckAgain = {}, onBackClick = {})
}
