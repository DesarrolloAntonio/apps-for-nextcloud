package com.desarrollodroide.nextcloudapps.feature.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Backdrop blur ("Liquid Glass"-style) for top and bottom bars. Records the
// scrolling content into a GraphicsLayer and re-draws it blurred behind a bar
// slot, with a vertical alpha mask so the edge facing the content fades
// seamlessly (no hard line).
//
// Usage:
//   val blur = rememberBackdropBlurState()
//   Scaffold(
//       topBar = { BackdropBlurTopBar(state = blur) { TopAppBar(...) } },
//       bottomBar = { BackdropBlurBottomBar(state = blur) { MyBottomBar(...) } }
//   ) { padding ->
//       Box(
//           Modifier
//               .padding(
//                   top = if (blur.isSupported) 0.dp else padding.calculateTopPadding(),
//                   bottom = if (blur.isSupported) 0.dp else padding.calculateBottomPadding()
//               )
//               .backdropBlurSource(blur)
//       ) {
//           // LazyColumn with contentPadding(top, bottom) = padding from Scaffold,
//           // so items still appear inside the visible area while content scrolls
//           // under the bars.
//       }
//   }
//
// Requires Android 12+ (API 31) for the underlying RenderEffect blur. On older
// versions [BackdropBlurState.isSupported] is false and the helpers degrade to
// no-ops; callers should fall back to a normal opaque/translucent bar.

@Stable
class BackdropBlurState internal constructor(
    internal val layer: GraphicsLayer,
    val isSupported: Boolean
) {
    // Window-space position of the scroll content (the source whose drawing was
    // recorded into [layer]). Bars use this to translate the layer so they
    // sample the region of source that is actually behind them.
    internal var sourcePositionInWindow: Offset by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdropBlurState(): BackdropBlurState {
    val layer = rememberGraphicsLayer()
    return remember(layer) {
        BackdropBlurState(
            layer = layer,
            isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        )
    }
}

/**
 * Apply to the scrolling content container so its drawing is recorded into
 * [state]'s layer. The container renders normally; the recording is reused by
 * [BackdropBlurTopBar] / [BackdropBlurBottomBar] for the blurred backdrop.
 *
 * On unsupported platforms returns the receiver unchanged.
 */
fun Modifier.backdropBlurSource(state: BackdropBlurState): Modifier =
    if (!state.isSupported) {
        this
    } else {
        this
            .onGloballyPositioned { coords ->
                state.sourcePositionInWindow = coords.positionInWindow()
            }
            .drawWithContent {
                state.layer.record { this@drawWithContent.drawContent() }
                drawLayer(state.layer)
            }
    }

/**
 * Wraps a top bar with a frosted-glass backdrop using [state]'s recorded layer.
 * The bottom edge of the bar fades to transparent so the transition into
 * content is seamless (iOS Liquid Glass-style).
 *
 * Renders, in order: blurred backdrop → tint → vertical alpha mask → [content].
 * The [content] (e.g. TopAppBar) should use [Color.Transparent] as its
 * containerColor so the backdrop shows through.
 *
 * @param fadeStartFraction fraction (0..1) of the bar height that stays fully
 *   opaque, measured from the top. The remaining [1 − fadeStartFraction]
 *   bottom portion fades to transparent.
 */
@Composable
fun BackdropBlurTopBar(
    state: BackdropBlurState,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 28.dp,
    tintAlpha: Float = 0.45f,
    fadeStartFraction: Float = 0.65f,
    fadeContentPadding: Dp = 0.dp,
    tintColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable () -> Unit
) {
    // Top bars typically already include the status bar inset, which doubles as
    // a buffer keeping titles inside the opaque region. Default padding is 0.
    BackdropBlurBar(
        state = state,
        modifier = modifier,
        blurRadius = blurRadius,
        tintAlpha = tintAlpha,
        fadeStartFraction = fadeStartFraction,
        fadeContentPadding = fadeContentPadding,
        tintColor = tintColor,
        fadeFromBottom = false,
        content = content
    )
}

/**
 * Bottom-bar mirror of [BackdropBlurTopBar]. The TOP edge of the bar fades to
 * transparent so the bar dissolves into the content above it.
 *
 * @param fadeStartFraction fraction (0..1) that stays fully opaque, measured
 *   from the bottom. The top [1 − fadeStartFraction] portion fades.
 */
@Composable
fun BackdropBlurBottomBar(
    state: BackdropBlurState,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 28.dp,
    tintAlpha: Float = 0.45f,
    fadeStartFraction: Float = 0.65f,
    fadeContentPadding: Dp = 16.dp,
    tintColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable () -> Unit
) {
    // Bottom bars don't get a free inset on top, so default to 16dp to push
    // the content below the fade region. Without this, the fade lands directly
    // over the bar's content (e.g., buttons appear half-faded).
    BackdropBlurBar(
        state = state,
        modifier = modifier,
        blurRadius = blurRadius,
        tintAlpha = tintAlpha,
        fadeStartFraction = fadeStartFraction,
        fadeContentPadding = fadeContentPadding,
        tintColor = tintColor,
        fadeFromBottom = true,
        content = content
    )
}

@Composable
private fun BackdropBlurBar(
    state: BackdropBlurState,
    modifier: Modifier,
    blurRadius: Dp,
    tintAlpha: Float,
    fadeStartFraction: Float,
    fadeContentPadding: Dp,
    tintColor: Color,
    fadeFromBottom: Boolean,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier) {
        if (state.isSupported) {
            // Track the bar's own window-Y so the layer can be translated to
            // show the source region that is actually behind this bar.
            var barTopY by remember { mutableStateOf(0f) }
            val opaqueStop = fadeStartFraction.coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .onGloballyPositioned { coords ->
                        barTopY = coords.positionInWindow().y
                    }
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = if (fadeFromBottom) {
                                // Transparent at TOP, opaque at BOTTOM.
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    (1f - opaqueStop) to Color.Black,
                                    1f to Color.Black
                                )
                            } else {
                                // Opaque at TOP, transparent at BOTTOM.
                                Brush.verticalGradient(
                                    0f to Color.Black,
                                    opaqueStop to Color.Black,
                                    1f to Color.Transparent
                                )
                            },
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .blur(
                            radius = blurRadius,
                            edgeTreatment = BlurredEdgeTreatment.Unbounded
                        )
                        .drawBehind {
                            val deltaY = barTopY - state.sourcePositionInWindow.y
                            translate(left = 0f, top = -deltaY) {
                                drawLayer(state.layer)
                            }
                        }
                )
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .background(tintColor.copy(alpha = tintAlpha))
                )
            }
        }
        // Content gets pushed away from the fade edge so it sits inside the
        // opaque region. Only applied when blur is supported (otherwise the
        // bar has its own divider/background that doesn't need the extra room).
        if (state.isSupported && fadeContentPadding > 0.dp) {
            Box(
                modifier = if (fadeFromBottom) {
                    Modifier.padding(top = fadeContentPadding)
                } else {
                    Modifier.padding(bottom = fadeContentPadding)
                }
            ) {
                content()
            }
        } else {
            content()
        }
    }
}
