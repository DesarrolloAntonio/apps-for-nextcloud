package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto

/**
 * A photo of a place. Behind it is the category of the place, which is what is seen while the photo arrives, when it
 * cannot be loaded, and when there is none.
 */
@Composable
fun PlaceImage(
    photo: PlacePhoto?,
    images: ImageAccess?,
    style: CategoryStyle,
    modifier: Modifier = Modifier,
    sizePx: Int = THUMBNAIL_PX,
    contentDescription: String? = null,
    glyphSize: Dp = 40.dp,
    contentScale: ContentScale = ContentScale.Crop,
    /** On the whole screen a photo that does not fill it would have the category around. */
    hasBackground: Boolean = true,
) {
    val colors = style.accent.colors()
    Box(modifier = if (hasBackground) modifier.background(colors.container) else modifier, contentAlignment = Alignment.Center) {
        if (hasBackground) CategoryGlyph(style, glyphSize, colors)
        if (photo != null) {
            TripbookImage(
                photo.localPath, photo::previewPath, images, contentDescription, sizePx, contentScale,
                saysWhenMissing = !hasBackground
            )
        }
    }
}
