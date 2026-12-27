package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapCamera
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryStyle
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Chooses a point by moving the map under a pin that stays in the middle. */
@Composable
fun LocationPicker(
    initial: GeoPoint?,
    /** What to show when there is no point yet: the other places are a better guess than the whole world. */
    nearby: List<GeoPoint>,
    style: CategoryStyle,
    onDismiss: () -> Unit,
    onChoose: (GeoPoint) -> Unit,
) {
    val state = rememberTripbookMapState()
    LaunchedEffect(Unit) {
        if (state.camera != null) return@LaunchedEffect
        when {
            initial != null -> state.fit(listOf(initial), maxZoom = CHOOSING_ZOOM)
            nearby.isNotEmpty() -> state.fit(nearby)
            else -> state.moveTo(START, animate = false)
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        MapStatusBar()
        Surface(Modifier.fillMaxSize().exposeTestTags(), color = MaterialTheme.colorScheme.background) {
            Box {
                TripbookMap(state, Modifier.fillMaxSize(), onClick = { point ->
                    state.camera?.let { state.moveTo(it.copy(center = point)) }
                })
                PlacePin(
                    name = stringResource(R.string.tripbook_chosen_point),
                    style = style,
                    isVisited = false,
                    isSelected = true,
                    modifier = Modifier.align(Alignment.Center)
                )
                TopBarButton(
                    Icons.Filled.Close,
                    stringResource(UiR.string.common_close),
                    onDismiss,
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).size(48.dp)
                )
                MapCredit(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(12.dp))
                Button(
                    onClick = { state.camera?.let { onChoose(it.center) } },
                    enabled = state.camera != null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 48.dp)
                        .testTag("tb_use_point")
                ) { Text(stringResource(R.string.tripbook_use_this_point)) }
            }
        }
    }
}

/** A dialog has a window of its own, which does not take the icons of the status bar from the theme of the app. */
@Composable
internal fun MapStatusBar() {
    val view = LocalView.current
    val isLight = MaterialTheme.colorScheme.surface.luminance() >= 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = isLight
            isAppearanceLightNavigationBars = isLight
        }
    }
}

private const val CHOOSING_ZOOM = 14.0
private val START = MapCamera(GeoPoint(47.0, 10.0), 3.0)
