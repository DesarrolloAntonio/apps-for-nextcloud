package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Keeps a list resting at its top there when [firstKey], the key of its first item, changes.
 *
 * With keys, a lazy list holds on to the first item it was showing, so whatever is added above it stays hidden
 * behind the top bar. Scrolled down, that is what the reader wants, and nothing changes; at the top it hides the
 * item they have just created.
 */
@Composable
fun StayAtTop(state: LazyListState, firstKey: Any?) {
    // An effect of the composition: it runs before the new items are laid out, with the old position still there.
    DisposableEffect(state, firstKey) {
        if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) {
            state.requestScrollToItem(0)
        }
        onDispose { }
    }
}

/** The same for a grid. */
@Composable
fun StayAtTop(state: LazyGridState, firstKey: Any?) {
    DisposableEffect(state, firstKey) {
        if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) {
            state.requestScrollToItem(0)
        }
        onDispose { }
    }
}
