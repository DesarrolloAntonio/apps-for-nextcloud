package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * Photos on the whole screen, one by one, to look at them closely. It draws the frame and the gestures; the photos and
 * what can be done with them are of whoever opens it.
 */
@Composable
fun PhotoViewer(
    count: Int,
    initialPage: Int,
    onDismiss: () -> Unit,
    /** What is said of the photo at the bottom. */
    caption: @Composable (page: Int) -> String?,
    actions: @Composable RowScope.(page: Int) -> Unit = {},
    photo: @Composable (page: Int, modifier: Modifier) -> Unit,
) {
    // The last one has been deleted from here.
    LaunchedEffect(count) { if (count == 0) onDismiss() }
    if (count == 0) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        SideEffect {
            // White icons over the black, whatever the theme.
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        val pager = rememberPagerState(initialPage.coerceIn(0, count - 1)) { count }
        Box(Modifier.fillMaxSize().background(Color.Black).exposeTestTags().testTag("photo_viewer")) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                Zoomable(isCurrent = pager.settledPage == page) { photo(page, Modifier.fillMaxSize()) }
            }
            val page = pager.currentPage.coerceAtMost(count - 1)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                TopBarButton(Icons.Filled.Close, stringResource(R.string.common_close), onDismiss)
                Spacer(Modifier.weight(1f))
                actions(page)
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                caption(page)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Color.White) }
                if (count > 1) {
                    Text(
                        stringResource(R.string.ui_photo_position, page + 1, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

/** Two fingers or a double tap get nearer. While it is whole, one finger is for going to the next photo. */
@Composable
private fun Zoomable(isCurrent: Boolean, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                fun zoomTo(newScale: Float, by: Offset) {
                    scale = newScale.coerceIn(1f, MAX_SCALE)
                    val limit = Offset(size.width * (scale - 1) / 2, size.height * (scale - 1) / 2)
                    offset = Offset(
                        (offset.x + by.x).coerceIn(-limit.x, limit.x), (offset.y + by.y).coerceIn(-limit.y, limit.y)
                    )
                }
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            zoomTo(scale * event.calculateZoom(), event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else DOUBLE_TAP_SCALE
                    offset = Offset.Zero
                })
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    ) { content() }
}

private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f
