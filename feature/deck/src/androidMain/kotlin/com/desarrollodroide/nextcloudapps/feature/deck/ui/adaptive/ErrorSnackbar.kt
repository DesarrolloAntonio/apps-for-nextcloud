package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.text.UiText

/** Says each [error] once: [onShown] has to clear it, or the same one could not be said again. */
@Composable
internal fun rememberErrorSnackbar(
    error: UiText?,
    onShown: () -> Unit,
    duration: SnackbarDuration = SnackbarDuration.Short
): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(message = error.asString(resources), duration = duration)
            onShown()
        }
    }
    return snackbar
}
