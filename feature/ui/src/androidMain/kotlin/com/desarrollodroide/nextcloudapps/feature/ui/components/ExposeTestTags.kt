package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Makes the `testTag`s of this subtree visible to the system UI tools.
 *
 * **Why it is needed and where.** On Android, UiAutomator does not see a `Modifier.testTag` unless
 * some ancestor declares `semantics { testTagsAsResourceId = true }`; `MainActivity` sets it on
 * the app's root Box and that is enough… for what hangs from that Box. But a **`Popup`** — and
 * therefore every `DropdownMenu`, and dialogs that use a Popup — **opens its own composition
 * root**, so the Box's property does not reach it. The `testTag`s are still there and the screen
 * looks fine, yet **every** `By.res` inside the menu fails at once, exactly as if the global
 * property were missing. It is costly to diagnose: the test screenshot shows the menu open and
 * correct.
 *
 * Apply it to the content of any Popup, menu or dialog you want to be able to select.
 */
fun Modifier.exposeTestTags(): Modifier =
    this.semantics { testTagsAsResourceId = true }
