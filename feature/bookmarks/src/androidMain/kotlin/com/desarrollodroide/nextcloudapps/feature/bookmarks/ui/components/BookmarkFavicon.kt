package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import org.koin.compose.koinInject

/**
 * A bookmark's favicon, the one Nextcloud Bookmarks itself stores
 * (`GET …/bookmark/{id}/favicon`, the same one the web draws).
 *
 * The domain's initial stays until the image has arrived, so it is also what is seen if the server has no favicon or
 * there is no network.
 *
 * Bookmarks created offline carry a negative id until they are uploaded: the server does not know them
 * yet, so nothing is requested. There is no early `return` for them, so that the tree is the same when the
 * id becomes a real one on sync.
 */
@Composable
internal fun BookmarkFavicon(
    bookmark: Bookmark,
    imageSize: Dp,
    letterSize: TextUnit,
    modifier: Modifier = Modifier
) {
    // There is no Koin in @Preview. It does not change at runtime, so the conditional call is stable.
    val sessionUseCase: SessionUseCase? = if (LocalInspectionMode.current) null else koinInject()
    val url = remember(sessionUseCase, bookmark.id) {
        val baseUrl = sessionUseCase?.currentSessionInfo()?.baseUrl?.trimEnd('/').orEmpty()
        if (bookmark.id <= 0 || baseUrl.isBlank()) {
            null
        } else {
            "$baseUrl/index.php/apps/bookmarks/public/rest/v2/bookmark/${bookmark.id}/favicon"
        }
    }
    val authHeader = remember(sessionUseCase) { sessionUseCase?.currentSessionInfo()?.authHeader.orEmpty() }
    var loaded by remember(url) { mutableStateOf(false) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (url == null || !loaded) {
            Text(
                text = domainInitial(bookmark.url),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = letterSize
            )
        }
        if (url != null) {
            AuthenticatedAsyncImage(
                url = url,
                contentDescription = null,
                authToken = authHeader,
                modifier = Modifier.size(imageSize),
                showLoadingIndicator = false,
                showErrorIcon = false,
                onSuccess = { loaded = true }
            )
        }
    }
}
