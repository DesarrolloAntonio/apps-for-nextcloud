package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush

/**
 * Subtle brand-tinted wash that fades into the surface by mid-screen.
 * Used on the launcher Home screen — mirrors iOS HomeView's
 * `LinearGradient([nextcloudBlue.opacity(0.1), .systemBackground], top → center)`.
 *
 * Uses `primary` (always saturated in M3, regardless of light/dark or seed
 * source) so the tint is visible on every theme. `primaryContainer` is
 * avoided for the wash because it can resolve to almost-white tones under
 * some palettes, which would make the wash invisible.
 */
@Composable
fun Modifier.brandTopWash(): Modifier = this.background(brandTopWashBrush())

/**
 * Full-screen brand wash with a dense plateau at the top (so a Haze-blurred
 * top bar has tinted source to pick up instead of averaging back to white)
 * and a soft decay into the surface across the rest. Used on per-feature
 * panes that have their own bars (News, Bookmarks, Deck).
 */
@Composable
fun Modifier.brandWashBackground(): Modifier = this.background(brandWashBrush())

@Composable
@ReadOnlyComposable
private fun brandTopWashBrush(): Brush =
    Brush.verticalGradient(
        0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        0.5f to MaterialTheme.colorScheme.surface,
        1f to MaterialTheme.colorScheme.surface
    )

@Composable
@ReadOnlyComposable
private fun brandWashBrush(): Brush =
    // Plateau through the bar's vertical extent (~0..0.20) so a Haze blur on
    // top has real tinted source to capture; gentle decay below. Slightly
    // lower alphas than you'd think — `primary` is always saturated so a
    // little goes a long way, and we want the wash to read as a hint of
    // colour, not a coloured fill.
    Brush.verticalGradient(
        0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        0.20f to MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
        0.55f to MaterialTheme.colorScheme.primary.copy(alpha = 0.02f),
        1f to MaterialTheme.colorScheme.surface
    )
