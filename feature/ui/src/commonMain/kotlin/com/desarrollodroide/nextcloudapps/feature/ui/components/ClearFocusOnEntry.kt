package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay

/**
 * Clears focus and hides the soft keyboard when the host composable first enters
 * composition — or every time [key] changes.
 *
 * Panes whose top area contains an always-visible search TextField can receive
 * initial focus when the adaptive scaffold (re)attaches the pane, which pops the
 * keyboard just by navigating into the screen. Call this at the top of the pane
 * body to neutralize it.
 *
 * On phones the scaffold PRE-composes the detail pane, so a pane-level call fires
 * while the pane is still hidden and the focus grab happens later, when the user
 * navigates into it. For that case call this at the adaptive-screen level with
 * `key = navigator.currentDestination` so it re-fires on every pane change.
 */
@Composable
fun ClearFocusOnEntry(key: Any? = Unit) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(key) {
        // A single clear is NOT enough: the scaffold hands focus to the pane's
        // first focusable at some point DURING the pane-enter transition, i.e.
        // after any post-composition effect has already run. Keep re-clearing
        // through the transition window; the loop is short enough that a user
        // can't meaningfully tap the search field before it ends.
        repeat(5) {
            focusManager.clearFocus()
            keyboardController?.hide()
            delay(100)
        }
    }
}
