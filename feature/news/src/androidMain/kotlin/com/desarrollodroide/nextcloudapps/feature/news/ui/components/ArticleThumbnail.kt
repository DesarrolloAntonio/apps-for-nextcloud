package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.ui.image.isImageTooLarge
import com.desarrollodroide.nextcloudapps.news.R

/**
 * The image of an article in the list, with its star on the outer corner.
 *
 * @param onTooLarge the size cap has not let it be downloaded.
 */
@Composable
internal fun ArticleThumbnail(
    url: String,
    isStarred: Boolean,
    position: ImagePosition,
    size: ImageSize,
    onTooLarge: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier) {
        ThumbnailImage(url, size, onTooLarge)
        if (isStarred) {
            val isLeft = position == ImagePosition.LEFT
            Box(
                modifier = Modifier
                    .align(if (isLeft) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (isLeft) (-4).dp else 4.dp, y = (-4).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                ArticleStar(size = 14.dp)
            }
        }
    }
}

/** The star of an article in the list. */
@Composable
internal fun ArticleStar(size: Dp) {
    Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = stringResource(R.string.news_starred),
        tint = StarColor,
        modifier = Modifier.size(size)
    )
}

internal val StarColor = Color(0xFFFFB300)

@Composable
private fun ThumbnailImage(url: String, size: ImageSize, onTooLarge: () -> Unit) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size.dimensions).clip(RoundedCornerShape(8.dp)),
        loading = {
            ThumbnailPlaceholder { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
        },
        error = { state ->
            // Rejected by the cap: draw nothing, not even the icon (the row removes it on the next frame).
            if (!state.result.throwable.isImageTooLarge()) {
                ThumbnailPlaceholder {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        success = { SubcomposeAsyncImageContent() },
        onError = { state -> if (state.result.throwable.isImageTooLarge()) onTooLarge() }
    )
}

@Composable
private fun ThumbnailPlaceholder(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) { content() }
}

private val ImageSize.dimensions: DpSize
    get() = when (this) {
        ImageSize.COMPACT -> DpSize(56.dp, 56.dp)
        ImageSize.LARGE -> DpSize(140.dp, 90.dp)
        ImageSize.SQUARE -> DpSize(90.dp, 90.dp)
    }
