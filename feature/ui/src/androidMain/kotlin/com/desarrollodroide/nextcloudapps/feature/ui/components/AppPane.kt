package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * The frame of a pane: its bar, what floats over it and the content, which passes under the bar when it is blurred.
 *
 * @param bar usually an [AppPaneBar]. It is another one while something is being selected.
 * @param hasBlur false for the narrow pane of a tablet: each pane blurs its own content, and the two bars side by side
 *   would have different tones, with a seam in the middle of the screen.
 * @param content gets the room that the bar takes from it, which has to be left free above. It is zero with an opaque
 *   bar, where the content starts below.
 */
@Composable
fun AppPane(
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    hasBlur: Boolean = true,
    snackbar: SnackbarHostState? = null,
    floatingButton: @Composable () -> Unit = {},
    content: @Composable (room: PaddingValues) -> Unit
) {
    val blur = rememberBackdropBlurState(enabled = hasBlur)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackdropBlurTopBar(state = blur) { bar() } },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floatingButton
    ) { insets ->
        val top = insets.calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (blur.isSupported) 0.dp else top, bottom = insets.calculateBottomPadding())
                .backdropBlurSource(blur)
        ) {
            content(PaddingValues(top = if (blur.isSupported) top else 0.dp))
        }
    }
}

/**
 * The bar of an [AppPane].
 *
 * @param onBackClick null where there is nothing to go back to: there is no arrow.
 * @param below what goes under the name, inside the same bar: a search field, some chips…
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPaneBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {}
) {
    Column(modifier) {
        // First, so that the focus on entry lands here and not on a search field with its keyboard.
        FocusSink()
        TopAppBar(
            title = {
                Column {
                    Text(text = title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    subtitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            navigationIcon = {
                onBackClick?.let {
                    TopBarButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = it
                    )
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
        below()
    }
}

/**
 * Pulling [content] down refreshes it. The wheel comes out below the bar, and only in the pane that was pulled: the ones
 * of a tablet share the state, and the other one has not been touched.
 *
 * @param room the one that [AppPane] gives.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    room: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var isPulledHere by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) isPulledHere = false }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing && isPulledHere,
        onRefresh = { isPulledHere = true; onRefresh() },
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing && isPulledHere,
                modifier = Modifier.align(Alignment.TopCenter).padding(room)
            )
        }
    ) { content() }
}
