package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto

/** A photo of a trip. The server makes its preview from the user's Files or from Immich. */
@Composable
fun TripPhotoImage(
    photo: TripPhoto,
    images: ImageAccess?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    sizePx: Int = THUMBNAIL_PX,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val isWhole = contentScale == ContentScale.Fit
    // On the whole screen a photo that does not fill it would have a grey around.
    Box(if (isWhole) modifier else modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        TripbookImage(
            photo.localPath, photo::previewPath, images, contentDescription, sizePx, contentScale,
            saysWhenMissing = isWhole
        )
    }
}
