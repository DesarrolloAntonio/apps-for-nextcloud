package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import org.koin.compose.koinInject

/**
 * A bookmark's favicon, the one Nextcloud Bookmarks itself stores
 * (`GET …/bookmark/{id}/favicon`, the same one the web draws). Cards used to only draw the
 * domain's initial: the API and the repository already supported it, but nobody used it.
 *
 * While loading, if the server has no favicon, or offline with no cache, [fallback] stays (the
 * usual initial). It is only removed once the image has arrived, so a transparent favicon never
 * shows on top of the letter.
 *
 * Bookmarks created offline carry a negative id until they are uploaded: the server does not know
 * them yet, so nothing is requested. No early `return`: the same tree for every case, also when a
 * bookmark goes from a negative id to a real one on sync.
 */
@Composable
internal fun BookmarkFavicon(
    bookmarkId: Int,
    modifier: Modifier = Modifier,
    imageSize: Dp = 24.dp,
    fallback: @Composable () -> Unit
) {
    // There is no Koin in @Preview. It does not change at runtime, so the conditional call is stable.
    val sessionUseCase: SessionUseCase? = if (LocalInspectionMode.current) null else koinInject()
    val url = remember(sessionUseCase, bookmarkId) {
        val baseUrl = sessionUseCase?.currentSessionInfo()?.baseUrl?.trimEnd('/').orEmpty()
        if (bookmarkId <= 0 || baseUrl.isBlank()) {
            null
        } else {
            "$baseUrl/index.php/apps/bookmarks/public/rest/v2/bookmark/$bookmarkId/favicon"
        }
    }
    val authHeader = remember(sessionUseCase) { sessionUseCase?.currentSessionInfo()?.authHeader.orEmpty() }
    var loaded by remember(url) { mutableStateOf(false) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (url == null || !loaded) fallback()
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
