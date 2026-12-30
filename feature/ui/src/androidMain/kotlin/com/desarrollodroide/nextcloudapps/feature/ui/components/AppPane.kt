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
 * The frame of a pane: its bars, what floats over it and the content, which passes under a bar when it is blurred.
 *
 * @param bar usually an [AppPaneBar]. It is another one while something is being selected.
 * @param hasBlur false for the narrow pane of a tablet: each pane blurs its own content, and the two bars side by side
 *   would have different tones, with a seam in the middle of the screen.
 * @param bottomBar what is fixed at the bottom, null if nothing. With blur the content passes under it, as under the
 *   one above. It gets the blur of the pane, for a [BackdropBlurBottomBar], and has to leave room by itself for the
 *   navigation bar of the system.
 * @param isUnderSystemBar the content goes on under the navigation bar of the system, which is transparent, instead of
 *   ending above it. It is only for a pane without a [bottomBar].
 * @param content gets the room that it has to leave free inside, above and below, because it passes under something
 *   there. Where it does not, it is zero: the content already starts below the bar, or ends above it.
 */
@Composable
fun AppPane(
    bar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    hasBlur: Boolean = true,
    snackbar: SnackbarHostState? = null,
    floatingButton: @Composable () -> Unit = {},
    bottomBar: (@Composable (blur: BackdropBlurState) -> Unit)? = null,
    isUnderSystemBar: Boolean = false,
    content: @Composable (room: PaddingValues) -> Unit
) {
    val blur = rememberBackdropBlurState(enabled = hasBlur)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackdropBlurTopBar(state = blur) { bar() } },
        bottomBar = { bottomBar?.invoke(blur) },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floatingButton
    ) { insets ->
        val top = insets.calculateTopPadding()
        val bottom = insets.calculateBottomPadding()
        val passesAbove = blur.isSupported
        val passesBelow = if (bottomBar != null) blur.isSupported else isUnderSystemBar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (passesAbove) 0.dp else top, bottom = if (passesBelow) 0.dp else bottom)
                .backdropBlurSource(blur)
        ) {
            content(PaddingValues(top = if (passesAbove) top else 0.dp, bottom = if (passesBelow) bottom else 0.dp))
        }
    }
}

/**
 * The bar of an [AppPane].
 *
 * @param onBackClick null where there is nothing to go back to: there is no arrow.
 * @param below what goes under the name, inside the same bar: a search field, some chips…
 */
@Composable
fun AppPaneBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {}
) = AppPaneBar(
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
    modifier = modifier,
    onBackClick = onBackClick,
    actions = actions,
    below = below
)

/**
 * The same with a [title] of its own, when a text and a smaller one under it are not enough. Inside it a `Text` has the
 * letter of the bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPaneBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {}
) {
    Column(modifier) {
        // First, so that the focus on entry lands here and not on a search field with its keyboard.
        FocusSink()
        TopAppBar(
            title = title,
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
 * Pulling [content] down refreshes it. The wheel comes out below the bar, and only in the pane that was pulled: the
 * ones of a tablet share the state, and the other one has not been touched.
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
                modifier = Modifier.align(Alignment.TopCenter).padding(top = room.calculateTopPadding())
            )
        }
    ) { content() }
}
