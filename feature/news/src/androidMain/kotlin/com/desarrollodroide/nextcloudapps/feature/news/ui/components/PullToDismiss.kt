package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What is on screen follows the finger when it is pulled down from its top, and [onDismiss] if it goes far enough. */
@Composable
internal fun rememberPullToDismiss(onDismiss: () -> Unit): PullToDismiss {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return remember(scope, density) {
        PullToDismiss(
            scope = scope,
            threshold = with(density) { 150.dp.toPx() },
            exit = with(density) { 400.dp.toPx() },
            onDismiss = { currentOnDismiss() }
        )
    }
}

/** It goes on what has the scroll inside, bars included: all of it moves, shrinks and fades. */
internal fun Modifier.pullToDismiss(pull: PullToDismiss): Modifier = nestedScroll(pull).graphicsLayer {
    val progress = pull.progress
    translationY = pull.offset
    scaleX = (1f - progress * 0.04f).coerceIn(0.88f, 1f)
    scaleY = scaleX
    alpha = (1f - progress * 0.35f).coerceIn(0f, 1f)
}

/**
 * @param threshold from here on, letting go dismisses it.
 * @param exit where it ends up when it is dismissed.
 */
internal class PullToDismiss(
    private val scope: CoroutineScope,
    private val threshold: Float,
    private val exit: Float,
    private val onDismiss: () -> Unit
) : NestedScrollConnection {

    private val pulled = Animatable(0f)

    val offset: Float get() = pulled.value
    val progress: Float get() = pulled.value / threshold

    private fun moveBy(delta: Float) {
        scope.launch { pulled.snapTo((pulled.value + delta).coerceAtLeast(0f)) }
    }

    /** What the content does not use, because it is already at its top, pulls it down. */
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        moveBy(available.y * RESISTANCE)
        return Offset(0f, available.y)
    }

    /** Going back up undoes the pull before moving the content. */
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (pulled.value <= 0f || available.y >= 0f) return Offset.Zero
        val undone = available.y.coerceAtLeast(-pulled.value)
        moveBy(undone)
        return Offset(0f, undone)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pulled.value >= threshold) {
            pulled.animateTo(exit, animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing))
            onDismiss()
        } else {
            pulled.animateTo(0f)
        }
        return Velocity.Zero
    }

    private companion object {
        /** The content moves less than the finger. */
        const val RESISTANCE = 0.45f
    }
}
