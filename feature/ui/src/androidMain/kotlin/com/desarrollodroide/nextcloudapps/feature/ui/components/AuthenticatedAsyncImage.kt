package com.desarrollodroide.nextcloudapps.feature.ui.components

import android.content.Context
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
import androidx.compose.ui.res.stringResource
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import com.desarrollodroide.nextcloudapps.ui.R
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One shared ImageLoader (and its HttpClient + Coil cache) per auth token. With one per image, a screen full of
 * attachments would spin up as many HttpClients and caches, never reused or closed. There's normally one token per
 * session, so this is effectively one loader.
 */
private val sharedImageLoaders = mutableMapOf<String, ImageLoader>()

/** Forgets every image that has been downloaded, in memory and on disk. The signed ones share the disk with the rest. */
suspend fun clearImageCaches(context: Context) {
    val loaders = withContext(Dispatchers.Main.immediate) {
        (sharedImageLoaders.values + SingletonImageLoader.get(context)).also { sharedImageLoaders.clear() }
    }
    withContext(Dispatchers.IO) {
        loaders.forEach { loader ->
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
    }
}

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
    onSuccess: (() -> Unit)? = null,
    onError: (() -> Unit)? = null
) {
    val platformContext = LocalPlatformContext.current
    
    // Reuse one loader per token across all attachment images.
    val imageLoader = remember(authToken) {
        sharedImageLoaders.getOrPut(authToken) {
            // It has to be named: there is another engine in the app, for WebDAV, and it could take that one.
            val httpClient = HttpClient(Android) {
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
        onError = onError?.let { callback -> { _: AsyncImagePainter.State.Error -> callback() } },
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
                        contentDescription = stringResource(R.string.ui_error_loading_image),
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
