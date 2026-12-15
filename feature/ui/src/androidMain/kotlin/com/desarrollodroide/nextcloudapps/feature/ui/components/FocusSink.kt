package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * Absorbs the pane's initial focus so a text field does not take it.
 *
 * When the adaptive scaffold attaches a pane, the system asks the `ComposeView` for focus and it gives it to the first
 * focusable target it finds. If that target is the search `TextField` — which lives at the very top, in the bar —
 * Compose opens the keyboard just because the screen was entered.
 *
 * Clearing the focus on entry does not avoid that, it UNDOES it: the keyboard pops up and quickly
 * disappears. This puts a focusable target BEFORE the field so the automatic capture lands there. Tapping
 * the field still focuses it normally.
 *
 * Place it as the FIRST child of the pane content (inside the `topBar`, before the bar). It is 1 dp and hidden from
 * accessibility, because it is not a control.
 */
@Composable
fun FocusSink(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(1.dp)
            .clearAndSetSemantics { }
            .focusable()
    )
}
