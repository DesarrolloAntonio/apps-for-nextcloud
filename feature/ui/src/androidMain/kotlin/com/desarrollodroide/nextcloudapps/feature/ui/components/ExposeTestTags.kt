package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Makes the `testTag`s of this subtree visible to the system UI tools.
 *
 * UiAutomator does not see a `Modifier.testTag` unless some ancestor declares
 * `semantics { testTagsAsResourceId = true }`. `MainActivity` sets it on the app's root Box, but a **`Popup`** (and
 * therefore every `DropdownMenu`) or a dialog **opens its own composition root**, and the Box's property does not reach
 * it: **every** `By.res` inside fails even though the menu is on screen.
 *
 * Apply it to the content of any Popup, menu or dialog you want to be able to select.
 */
fun Modifier.exposeTestTags(): Modifier =
    this.semantics { testTagsAsResourceId = true }

/** The [tag], or nothing if it is null, for the components that receive the `testTag` of a piece of theirs. */
internal fun Modifier.optionalTestTag(tag: String?): Modifier = if (tag != null) testTag(tag) else this
