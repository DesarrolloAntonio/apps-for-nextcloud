package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** Any color, by its hue, its saturation and its brightness. The colors come and go in hexadecimal, without the '#'. */
@Composable
fun SimpleColorPicker(
    currentColor: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var picked by remember { mutableStateOf(hsvOf(currentColor)) }
    val pick = { hsv: Hsv ->
        picked = hsv
        onColorSelected(hsv.toHex())
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SaturationPanel(picked, onPick = { saturation, value -> pick(Hsv(picked.hue, saturation, value)) })
        HueBar(picked.hue, onPick = { pick(picked.copy(hue = it)) })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(picked.toColor())
                    .border(width = 2.dp, color = MaterialTheme.colorScheme.outline, shape = CircleShape)
            )
            Text(
                text = "#${picked.toHex()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The saturation goes from left to right and the brightness from bottom to top. */
@Composable
private fun SaturationPanel(picked: Hsv, onPick: (saturation: Float, value: Float) -> Unit) {
    val hue = Hsv(picked.hue, saturation = 1f, value = 1f).toColor()
    val currentOnPick by rememberUpdatedState(onPick)
    Canvas(
        modifier = Modifier
            .size(250.dp)
            .clip(RoundedCornerShape(12.dp))
            .onTouch { position, size ->
                val radius = PanelMarkRadius.toPx()
                currentOnPick(
                    fractionAt(position.x, size.width.toFloat(), radius),
                    1f - fractionAt(position.y, size.height.toFloat(), radius)
                )
            }
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, hue)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val radius = PanelMarkRadius.toPx()
        drawMark(
            center = Offset(
                markAt(picked.saturation, size.width, radius),
                markAt(1f - picked.value, size.height, radius)
            ),
            radius = radius
        )
    }
}

@Composable
private fun HueBar(hue: Float, onPick: (Float) -> Unit) {
    val currentOnPick by rememberUpdatedState(onPick)
    Canvas(
        modifier = Modifier
            .height(40.dp)
            .width(250.dp)
            .clip(RoundedCornerShape(20.dp))
            .onTouch { position, size ->
                currentOnPick(fractionAt(position.x, size.width.toFloat(), BarMarkRadius.toPx()) * MAX_HUE)
            }
    ) {
        drawRect(Brush.horizontalGradient(rainbow))
        val radius = BarMarkRadius.toPx()
        drawMark(center = Offset(markAt(hue / MAX_HUE, size.width, radius), size.height / 2), radius = radius)
    }
}

private val PanelMarkRadius = 8.dp
private val BarMarkRadius = 15.dp

private const val MAX_HUE = 360f

/** Red, yellow, green, cyan, blue, magenta and red again: between each two, the hue changes in a straight line. */
private val rainbow = (0..6).map { Hsv(hue = it * 60f, saturation = 1f, value = 1f).toColor() }

/**
 * Tells where the finger is, when it lands and while it is dragged.
 *
 * @param onTouch the first one is kept: starting the gestures again with each color would end the drag. It has to read
 *   from a state whatever changes.
 */
private fun Modifier.onTouch(onTouch: Density.(position: Offset, size: IntSize) -> Unit): Modifier = this
    .pointerInput(Unit) { detectTapGestures(onPress = { onTouch(it, size) }) }
    .pointerInput(Unit) { detectDragGestures { change, _ -> onTouch(change.position, size) } }

/** White with a black edge, to be seen over any color. */
private fun DrawScope.drawMark(center: Offset, radius: Float) {
    drawCircle(color = Color.White, radius = radius, center = center, style = Stroke(width = 3.dp.toPx()))
    drawCircle(color = Color.Black, radius = radius, center = center, style = Stroke(width = 1.dp.toPx()))
}

/**
 * How far along [length] a touch is, from 0 to 1. The mark is drawn whole, so its center does not get to the edges:
 * from its [radius] outwards it is already 0 or 1.
 */
internal fun fractionAt(position: Float, length: Float, radius: Float): Float =
    ((position - radius) / (length - 2 * radius)).coerceIn(0f, 1f)

/** Where the center of the mark goes. */
internal fun markAt(fraction: Float, length: Float, radius: Float): Float =
    (fraction * length).coerceIn(radius, maxOf(length - radius, radius))

/** @param hue from 0 to 360. The other two, from 0 to 1. */
internal data class Hsv(val hue: Float, val saturation: Float, val value: Float) {

    fun toColor(): Color = Color.hsv(hue, saturation, value)

    fun toHex(): String = (toColor().toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')
}

internal fun hsvOf(hex: String): Hsv {
    val color = ColorUtils.parseColorString(hex)
    val max = maxOf(color.red, color.green, color.blue)
    val delta = max - minOf(color.red, color.green, color.blue)
    val sixth = when {
        delta == 0f -> 0f
        max == color.red -> ((color.green - color.blue) / delta).mod(6f)
        max == color.green -> (color.blue - color.red) / delta + 2f
        else -> (color.red - color.green) / delta + 4f
    }
    return Hsv(hue = sixth * 60f, saturation = if (max == 0f) 0f else delta / max, value = max)
}

@ThemePreviews
@Composable
private fun SimpleColorPickerPreview() {
    AppTheme { SimpleColorPicker(currentColor = "0082c9", onColorSelected = {}) }
}
