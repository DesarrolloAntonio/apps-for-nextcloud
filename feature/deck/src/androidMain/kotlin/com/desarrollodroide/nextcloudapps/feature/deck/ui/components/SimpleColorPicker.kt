package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SimpleColorPicker(
    currentColor: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var hsv by remember { 
        mutableStateOf(hexToHsv(currentColor))
    }
    
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Saturation/Value panel
        SatValPanel(
            hue = hsv[0],
            currentSat = hsv[1],
            currentVal = hsv[2]
        ) { sat, value ->
            hsv = floatArrayOf(hsv[0], sat, value)
            onColorSelected(hsvToHex(hsv[0], sat, value))
        }
        
        // Hue bar
        HueBar(
            currentHue = hsv[0]
        ) { hue ->
            hsv = floatArrayOf(hue, hsv[1], hsv[2])
            onColorSelected(hsvToHex(hue, hsv[1], hsv[2]))
        }
        
        // Color preview with hex code
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(hsvToComposeColor(hsv[0], hsv[1], hsv[2]))
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            Text(
                text = "#${hsvToHex(hsv[0], hsv[1], hsv[2])}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SatValPanel(
    hue: Float,
    currentSat: Float,
    currentVal: Float,
    setSatVal: (Float, Float) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var panelSize by remember { mutableStateOf(Size.Zero) }
    
    // Define indicator radius in pixels - will be calculated in Canvas scope
    var indicatorRadiusPx by remember { mutableFloatStateOf(0f) }
    
    val indicatorOffset = remember(currentSat, currentVal, panelSize, indicatorRadiusPx) {
        mutableStateOf(
            Offset(
                (currentSat * panelSize.width).coerceIn(indicatorRadiusPx, maxOf(panelSize.width - indicatorRadiusPx, indicatorRadiusPx)),
                ((1f - currentVal) * panelSize.height).coerceIn(indicatorRadiusPx, maxOf(panelSize.height - indicatorRadiusPx, indicatorRadiusPx))
            )
        )
    }

    Canvas(
        modifier = Modifier
            .size(250.dp)
            .clip(RoundedCornerShape(12.dp))
            .onSizeChanged { size ->
                panelSize = Size(size.width.toFloat(), size.height.toFloat())
                // Update indicator position when size changes
                if (indicatorRadiusPx > 0) {
                    indicatorOffset.value = Offset(
                        (currentSat * size.width).coerceIn(indicatorRadiusPx, size.width - indicatorRadiusPx),
                        ((1f - currentVal) * size.height).coerceIn(indicatorRadiusPx, size.height - indicatorRadiusPx)
                    )
                }
            }
            .emitDragGesture(interactionSource)
    ) {
        // Calculate indicator radius in Canvas scope where we have access to toPx()
        indicatorRadiusPx = 8.dp.toPx()
        
        // Draw saturation gradient (horizontal)
        for (x in 0 until size.width.toInt()) {
            val saturation = x / size.width
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        hsvToComposeColor(hue, saturation, 1f),
                        Color.Black
                    )
                ),
                start = Offset(x.toFloat(), 0f),
                end = Offset(x.toFloat(), size.height),
                strokeWidth = 1.5f
            )
        }
        
        // Collect press interactions
        scope.collectForPress(interactionSource) { pressPosition ->
            val newOffset = Offset(
                pressPosition.x.coerceIn(indicatorRadiusPx, panelSize.width - indicatorRadiusPx),
                pressPosition.y.coerceIn(indicatorRadiusPx, panelSize.height - indicatorRadiusPx)
            )
            indicatorOffset.value = newOffset
            
            // Calculate saturation and value based on the constrained position
            val effectiveWidth = panelSize.width - (2 * indicatorRadiusPx)
            val effectiveHeight = panelSize.height - (2 * indicatorRadiusPx)
            val adjustedX = newOffset.x - indicatorRadiusPx
            val adjustedY = newOffset.y - indicatorRadiusPx
            
            val sat = (adjustedX / effectiveWidth).coerceIn(0f, 1f)
            val value = (1f - adjustedY / effectiveHeight).coerceIn(0f, 1f)
            setSatVal(sat, value)
        }
        
        // Draw selection indicator with fixed radius
        drawCircle(
            color = Color.White,
            radius = indicatorRadiusPx,
            center = indicatorOffset.value,
            style = Stroke(width = 3.dp.toPx())
        )
        drawCircle(
            color = Color.Black,
            radius = indicatorRadiusPx,
            center = indicatorOffset.value,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

@Composable
fun HueBar(
    currentHue: Float,
    setHue: (Float) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var barWidth by remember { mutableFloatStateOf(0f) }
    var barHeight by remember { mutableFloatStateOf(0f) }
    
    // Indicator radius will be calculated in Canvas scope
    var indicatorRadiusPx by remember { mutableFloatStateOf(0f) }
    
    val indicatorOffset = remember(currentHue, barWidth, barHeight, indicatorRadiusPx) {
        mutableStateOf(
            if (barWidth > 0 && indicatorRadiusPx > 0) {
                val xPos = ((currentHue / 360f) * barWidth).coerceIn(
                    indicatorRadiusPx,
                    maxOf(barWidth - indicatorRadiusPx, indicatorRadiusPx)
                )
                Offset(xPos, barHeight / 2f)
            } else {
                Offset(0f, 0f)
            }
        )
    }

    Canvas(
        modifier = Modifier
            .height(40.dp)
            .width(250.dp)
            .clip(RoundedCornerShape(20.dp))
            .onSizeChanged { size ->
                barWidth = size.width.toFloat()
                barHeight = size.height.toFloat()
                // Update position when size changes and we have the radius
                if (indicatorRadiusPx > 0) {
                    val xPos = ((currentHue / 360f) * barWidth).coerceIn(
                        indicatorRadiusPx,
                        barWidth - indicatorRadiusPx
                    )
                    indicatorOffset.value = Offset(xPos, barHeight / 2f)
                }
            }
            .emitDragGesture(interactionSource)
    ) {
        // Calculate indicator radius in Canvas scope where we have access to toPx()
        indicatorRadiusPx = 15.dp.toPx()
        
        // Draw hue gradient
        for (x in 0 until size.width.toInt()) {
            val hue = (x / size.width) * 360f
            drawLine(
                color = hsvToComposeColor(hue, 1f, 1f),
                start = Offset(x.toFloat(), 0f),
                end = Offset(x.toFloat(), size.height),
                strokeWidth = 1.5f
            )
        }
        
        // Collect press interactions
        scope.collectForPress(interactionSource) { pressPosition ->
            // Constrain X position to keep indicator fully within the bar
            val newX = pressPosition.x.coerceIn(indicatorRadiusPx, barWidth - indicatorRadiusPx)
            // Keep Y position fixed at center to prevent vertical movement
            indicatorOffset.value = Offset(newX, barHeight / 2f)
            
            // Calculate hue based on the constrained position
            val effectiveWidth = barWidth - (2 * indicatorRadiusPx)
            val adjustedX = newX - indicatorRadiusPx
            val selectedHue = (adjustedX / effectiveWidth * 360f).coerceIn(0f, 360f)
            setHue(selectedHue)
        }
        
        // Draw selection indicator with fixed radius
        val radius = minOf(indicatorRadiusPx, size.height / 2 - 2.dp.toPx())
        drawCircle(
            color = Color.White,
            radius = radius,
            center = indicatorOffset.value,
            style = Stroke(width = 3.dp.toPx())
        )
        drawCircle(
            color = Color.Black,
            radius = radius,
            center = indicatorOffset.value,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

// Extension function to handle drag gestures
private fun Modifier.emitDragGesture(
    interactionSource: MutableInteractionSource
): Modifier = composed {
    val scope = rememberCoroutineScope()
    
    pointerInput(Unit) {
        detectDragGestures { change, _ ->
            scope.launch {
                interactionSource.emit(PressInteraction.Press(change.position))
            }
        }
    }.clickable(interactionSource, null) {}
}

// Coroutine helper for collecting press interactions
private fun CoroutineScope.collectForPress(
    interactionSource: MutableInteractionSource,
    setOffset: (Offset) -> Unit
) {
    launch {
        interactionSource.interactions.collect { interaction ->
            (interaction as? PressInteraction.Press)
                ?.pressPosition
                ?.let(setOffset)
        }
    }
}

// Color conversion helpers (KMP-compatible)
private fun hexToHsv(hex: String): FloatArray {
    val color = parseHexToColor(hex)
    val r = color.red
    val g = color.green
    val b = color.blue
    
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    
    // Hue calculation
    val hue = when {
        delta == 0f -> 0f
        max == r -> ((g - b) / delta).mod(6f) * 60f
        max == g -> ((b - r) / delta + 2f) * 60f
        else -> ((r - g) / delta + 4f) * 60f
    }
    
    // Saturation calculation
    val saturation = if (max == 0f) 0f else delta / max
    
    // Value/Brightness
    val value = max
    
    return floatArrayOf(hue, saturation, value)
}

private fun hsvToHex(hue: Float, saturation: Float, value: Float): String {
    val c = value * saturation
    val x = c * (1f - kotlin.math.abs(((hue / 60f).mod(2f)) - 1f))
    val m = value - c
    
    val (r, g, b) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    
    val red = ((r + m) * 255).toInt().coerceIn(0, 255)
    val green = ((g + m) * 255).toInt().coerceIn(0, 255)
    val blue = ((b + m) * 255).toInt().coerceIn(0, 255)
    
    // KMM-compatible hex formatting using padStart instead of String.format
    val redHex = red.toString(16).padStart(2, '0')
    val greenHex = green.toString(16).padStart(2, '0')
    val blueHex = blue.toString(16).padStart(2, '0')
    
    return "$redHex$greenHex$blueHex"
}

private fun hsvToComposeColor(hue: Float, saturation: Float, value: Float): Color {
    val c = value * saturation
    val x = c * (1f - kotlin.math.abs(((hue / 60f).mod(2f)) - 1f))
    val m = value - c
    
    val (r, g, b) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    
    return Color(r + m, g + m, b + m)
}

private fun parseHexToColor(hex: String): Color {
    return try {
        val cleanHex = hex.removePrefix("#")
        Color(cleanHex.toLong(16) or 0xFF000000)
    } catch (e: Exception) {
        Color(0xFF0082C9) // Default Nextcloud blue
    }
}

private fun Float.mod(other: Float): Float = ((this % other) + other) % other