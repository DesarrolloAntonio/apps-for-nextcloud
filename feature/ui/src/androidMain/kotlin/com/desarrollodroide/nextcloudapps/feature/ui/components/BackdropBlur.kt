package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

// Backdrop blur ("Liquid Glass"-style) for top/bottom bars, powered by Haze.
//
// Public API kept stable so call sites don't change:
//   - rememberBackdropBlurState()
//   - Modifier.backdropBlurSource(state)
//   - BackdropBlurTopBar(state) { ... }
//   - BackdropBlurBottomBar(state) { ... }
//
// Internally each bar uses Haze's `hazeEffect` with a vertical alpha mask so
// the edge facing the content fades to transparent (no hard cut), and an
// optional progressive blur so the blur radius itself ramps from full to zero
// across the fade region — eliminating the "blur edge" line that bare alpha
// masking can leave behind.
//
// The underlying RenderEffect blur needs Android 12+ (API 31), which is the app's minSdk since
// 2026-08-09 — so the only thing that turns it off now is the user's own setting. When
// [BackdropBlurState.isSupported] is false the helpers degrade to no-ops and callers get a plain
// opaque bar.

@Stable
class BackdropBlurState internal constructor(
    internal val hazeState: HazeState,
    /**
     * El desenfoque está activo.
     *
     * Desde que el `minSdk` es 31 (2026-08-09) esto sólo depende del usuario: la plataforma
     * siempre puede. Antes había un segundo flag, `showFallbackFade`, para pintar un degradado de
     * separación donde no se podía desenfocar; con Android 12 garantizado ese caso no existe y se
     * ha borrado —junto con `TopFadeOverlay`—, que además era el que se colaba como «una sombra
     * debajo de la topbar» cuando el usuario apagaba el blur a propósito (AND-761).
     */
    val isSupported: Boolean
)

@Composable
fun rememberBackdropBlurState(
    /**
     * Apaga el desenfoque en esta pantalla aunque el usuario lo tenga activado.
     *
     * Lo usa la barra lateral de Notes en tablet: los dos paneles están pegados, cada uno desenfoca
     * su propio contenido y las dos cabeceras salían de tonos distintos con un corte vertical recto
     * a media pantalla.
     */
    enabled: Boolean = true
): BackdropBlurState {
    val hazeState = remember { HazeState() }
    val enabledByUser = LocalBackdropBlurEnabled.current && enabled
    return remember(hazeState, enabledByUser) {
        // `isSupported` en false hace que todo degrade a barras opacas, así que apagar el
        // desenfoque no obliga a tocar ningún call site por el layout.
        BackdropBlurState(hazeState = hazeState, isSupported = enabledByUser)
    }
}

/**
 * Apply to the scrolling content container so Haze can capture its drawing
 * and re-use it as the source for the blur in any [BackdropBlurTopBar] /
 * [BackdropBlurBottomBar] sharing the same [state].
 *
 * On unsupported platforms returns the receiver unchanged.
 */
fun Modifier.backdropBlurSource(state: BackdropBlurState): Modifier =
    if (!state.isSupported) this else this.hazeSource(state.hazeState)

@Composable
fun BackdropBlurTopBar(
    state: BackdropBlurState,
    modifier: Modifier = Modifier,
    @OptIn(ExperimentalHazeMaterialsApi::class)
    style: HazeStyle = HazeMaterials.ultraThick(),
    tintColor: Color = MaterialTheme.colorScheme.background,
    tintAlpha: Float = 0f,
    content: @Composable () -> Unit
) {
    BackdropBlurBar(
        state = state,
        modifier = modifier,
        style = style,
        tintColor = tintColor,
        tintAlpha = tintAlpha,
        fadeFromBottom = false,
        content = content
    )
}

/** Bottom-bar mirror of [BackdropBlurTopBar] — fades the TOP edge into the
 *  content above it. */
@Composable
fun BackdropBlurBottomBar(
    state: BackdropBlurState,
    modifier: Modifier = Modifier,
    @OptIn(ExperimentalHazeMaterialsApi::class)
    style: HazeStyle = HazeMaterials.ultraThick(),
    tintColor: Color = MaterialTheme.colorScheme.background,
    tintAlpha: Float = 0f,
    content: @Composable () -> Unit
) {
    BackdropBlurBar(
        state = state,
        modifier = modifier,
        style = style,
        tintColor = tintColor,
        tintAlpha = tintAlpha,
        fadeFromBottom = true,
        content = content
    )
}

@Composable
private fun BackdropBlurBar(
    state: BackdropBlurState,
    modifier: Modifier,
    style: HazeStyle,
    tintColor: Color,
    tintAlpha: Float,
    fadeFromBottom: Boolean,
    content: @Composable () -> Unit
) {
    val barModifier = if (state.isSupported) {
        // Vertical alpha mask: most of the bar is fully opaque (so titles/icons
        // sit on a solid frosted backdrop and don't compete with text scrolling
        // behind), and only the last ~20% near the content-facing edge fades
        // to transparent for the soft transition. Haze uses the alpha channel
        // only — the RGB is ignored.
        val mask = if (fadeFromBottom) {
            // Bottom bar: fade IN at TOP edge (0..0.20), then opaque.
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.20f to Color.Black,
                1f to Color.Black
            )
        } else {
            // Top bar: opaque, then fade OUT at BOTTOM edge (0.80..1).
            Brush.verticalGradient(
                0f to Color.Black,
                0.80f to Color.Black,
                1f to Color.Transparent
            )
        }
        // Progressive blur: full-strength where the bar's content actually
        // sits, fading toward the content-facing edge. Both bars peak the
        // blur where the user's eye lands on the chrome (icons/title at the
        // top, chips at the top of the bottom bar) so frosted glass reads
        // equally on both. The opposite end (anchored to status / nav bar)
        // doesn't need full blur — there's nothing interesting behind it.
        val progressive = if (fadeFromBottom) {
            // Mirror of the top bar: full blur where the chrome content sits
            // (top of the bottom bar = chips) and a soft decay toward the
            // anchored edge. Same gradient direction as the top bar so the
            // two bars feel consistently frosted.
            HazeProgressive.verticalGradient(
                startIntensity = 1f,  // chips area
                endIntensity = 0.5f   // toward the system nav — half-blur is enough
            )
        } else {
            HazeProgressive.verticalGradient(
                startIntensity = 1f,
                endIntensity = 0f
            )
        }
        Modifier.hazeEffect(state = state.hazeState, style = style) {
            this.mask = mask
            this.progressive = progressive
            // Override the style's built-in tints. tintAlpha = 0 disables ALL
            // tinting (including the white tint that ships with HazeMaterials
            // presets), so the bar shows the pure blurred backdrop. Useful
            // when the page background isn't white and you don't want a
            // colour cast on top of it.
            this.tints = if (tintAlpha > 0f) {
                listOf(HazeTint(tintColor.copy(alpha = tintAlpha)))
            } else {
                emptyList()
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(barModifier)) {
        content()
    }
}
