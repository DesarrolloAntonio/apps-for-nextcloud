package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** For what has a size of its own and a text inside: with larger letters it grows too, or the text would be cut. */
@Composable
fun Dp.growingWithText(): Dp = this * LocalDensity.current.fontScale.coerceAtLeast(1f)
