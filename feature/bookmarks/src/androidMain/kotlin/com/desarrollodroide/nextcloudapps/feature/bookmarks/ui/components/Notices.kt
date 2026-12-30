package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.text.UiText

/**
 * Where the notices of the ViewModel are shown, also the errors of the actions.
 *
 * @param notice the one waiting to be shown, or null.
 * @param onShown takes it away, so that it is told once.
 */
@Composable
internal fun rememberNotices(notice: UiText?, onShown: () -> Unit): SnackbarHostState {
    val host = remember { SnackbarHostState() }
    val text = notice?.asString()
    LaunchedEffect(text) {
        if (text != null) {
            host.showSnackbar(text)
            onShown()
        }
    }
    return host
}
