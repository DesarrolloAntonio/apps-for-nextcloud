package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Why a form was not saved. It goes under its bar, beside "Save": the form itself can be anywhere when it is touched. */
@Composable
fun FormError(text: String, modifier: Modifier = Modifier) = Text(
    text,
    color = MaterialTheme.colorScheme.onErrorContainer,
    style = MaterialTheme.typography.bodyMedium,
    modifier = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.errorContainer)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
)
