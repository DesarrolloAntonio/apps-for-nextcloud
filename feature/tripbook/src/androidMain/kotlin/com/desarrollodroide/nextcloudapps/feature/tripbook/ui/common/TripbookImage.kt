package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.tripbook.R

/** The sizes the images are asked in: few of them, so that the same one is used in several places. */
const val THUMBNAIL_PX = 512
const val LARGE_PX = 1280

/**
 * An image of the server, or the one that is on this device: it is not uploaded yet, or its trip was downloaded. While
 * it arrives nothing is drawn: what goes behind it is seen.
 *
 * Without a connection the large one is often not here, and the one of the lists is.
 */
@Composable
internal fun TripbookImage(
    localPath: String?,
    previewPath: (sizePx: Int) -> String?,
    images: ImageAccess?,
    contentDescription: String?,
    sizePx: Int,
    contentScale: ContentScale,
    /** Where there is nothing else to look at, a photo that is not here says so. */
    saysWhenMissing: Boolean = false,
) {
    val sizes = if (localPath != null) listOf(sizePx) else listOf(sizePx, THUMBNAIL_PX).distinct()
    val wanted = localPath?.let { "file://$it" } ?: previewPath(sizePx)?.let { images?.url(it) } ?: return
    var failures by remember(wanted) { mutableIntStateOf(0) }
    if (failures == sizes.size) {
        // It is still what is touched to open it.
        if (saysWhenMissing) MissingPhoto()
        else Box(Modifier.fillMaxSize().semantics { contentDescription?.let { this.contentDescription = it } })
        return
    }
    AuthenticatedAsyncImage(
        url = if (failures == 0) wanted else previewPath(sizes[failures])?.let { images?.url(it) } ?: return,
        contentDescription = contentDescription,
        authToken = images?.authHeader.orEmpty(),
        contentScale = contentScale,
        showLoadingIndicator = false,
        showErrorIcon = false,
        onError = { failures++ },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun MissingPhoto() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().padding(32.dp).testTag("tb_photo_missing")
    ) {
        Icon(Icons.Filled.BrokenImage, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
        Text(
            stringResource(R.string.tripbook_photo_missing),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center
        )
    }
}
