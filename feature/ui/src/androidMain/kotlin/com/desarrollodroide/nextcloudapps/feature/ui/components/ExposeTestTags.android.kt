package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

actual fun Modifier.exposeTestTags(): Modifier =
    this.semantics { testTagsAsResourceId = true }
