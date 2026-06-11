package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * Clears focus and hides the soft keyboard when the host composable first enters
 * composition.
 *
 * Panes whose top area contains an always-visible search TextField can receive
 * initial focus when the adaptive scaffold (re)attaches the pane, which pops the
 * keyboard just by navigating into the screen. Call this at the top of the pane
 * body to neutralize it.
 */
@Composable
fun ClearFocusOnEntry() {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus()
        keyboardController?.hide()
    }
}
