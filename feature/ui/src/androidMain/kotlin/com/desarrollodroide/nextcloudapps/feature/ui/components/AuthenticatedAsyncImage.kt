package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.utils.io.core.String

/**
 * One shared ImageLoader (and its HttpClient + Coil cache) per auth token.
 * Previously every AuthenticatedAsyncImage built its own loader keyed on
 * (token, url), so a screen full of attachments span up N HttpClients +
 * N caches that were never reused or closed. Keyed by token only —
 * there's normally one token per session, so this is effectively one loader.
 */
private val sharedImageLoaders = mutableMapOf<String, ImageLoader>()

@Composable
fun AuthenticatedAsyncImage(
    url: String,
    contentDescription: String?,
    authToken: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    placeholder: Painter? = null,
    error: Painter? = null,
    showLoadingIndicator: Boolean = true,
    showErrorIcon: Boolean = true,
    /**
     * Called when the image has been drawn. For callers that show something else in the meantime
     * (a bookmark's initial until its favicon arrives) and remove it only if the image arrives.
     */
    onSuccess: (() -> Unit)? = null
) {
    val platformContext = LocalPlatformContext.current
    
    // Reuse one loader per token across all attachment images.
    val imageLoader = remember(authToken) {
        sharedImageLoaders.getOrPut(authToken) {
            val httpClient = HttpClient {
                defaultRequest {
                    header("Authorization", authToken)
                    header("OCS-APIRequest", "true")
                    header("Accept", "image/*,*/*")
                    header("User-Agent", "NextcloudApps/1.0")
                    header("X-Requested-With", "XMLHttpRequest")
                    header("Cache-Control", "no-cache")
                }

                install(HttpCookies)

                install(HttpTimeout) {
                    requestTimeoutMillis = 30000
                    connectTimeoutMillis = 15000
                    socketTimeoutMillis = 30000
                }
            }

            ImageLoader.Builder(platformContext)
                .components {
                    add(KtorNetworkFetcherFactory(httpClient = httpClient))
                }
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .crossfade(true)
                .build()
        }
    }
    
    SubcomposeAsyncImage(
        model = url,
        contentDescription = contentDescription,
        imageLoader = imageLoader,
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
        onSuccess = onSuccess?.let { callback -> { _: AsyncImagePainter.State.Success -> callback() } },
        loading = {
            if (showLoadingIndicator) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                placeholder?.let {
                    Image(
                        painter = it,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        alignment = alignment,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        },
        error = {
            if (showErrorIcon) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = "Error loading image",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                error?.let {
                    Image(
                        painter = it,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        alignment = alignment,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        },
        success = {
            SubcomposeAsyncImageContent()
        }
    )
}
