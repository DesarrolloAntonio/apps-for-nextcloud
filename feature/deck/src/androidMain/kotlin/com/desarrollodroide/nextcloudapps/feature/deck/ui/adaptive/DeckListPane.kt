package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState

/**
 * The frame of the boards and of the upcoming cards. It is an `AppPane` whose list also passes under the bar of the
 * system at the bottom.
 *
 * @param content gets the room that the bar takes from it, which has to be left free above. It is zero with an opaque
 *   bar, where the content starts below.
 */
@Composable
internal fun DeckListPane(
    bar: @Composable () -> Unit,
    snackbar: SnackbarHostState,
    floatingButton: @Composable () -> Unit = {},
    content: @Composable (top: Dp) -> Unit
) {
    val blur = rememberBackdropBlurState()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackdropBlurTopBar(state = blur) { bar() } },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = floatingButton
    ) { insets ->
        val top = insets.calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (blur.isSupported) 0.dp else top)
                .backdropBlurSource(blur)
        ) {
            content(if (blur.isSupported) top else 0.dp)
        }
    }
}
