package com.desarrollodroide.nextcloudapps

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.NetworkFetcher
import coil3.network.ktor3.asNetworkClient
import coil3.request.CachePolicy
import coil3.request.crossfade
import io.ktor.client.HttpClient
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.ui.image.SizeCappedNetworkClient
import com.desarrollodroide.nextcloudapps.navigation.NextcloudNavHost
import com.desarrollodroide.nextcloudapps.theme.AppTheme
import org.koin.compose.KoinContext
import org.koin.compose.koinInject

@Composable
@Preview
fun App() {
    AppTheme {
        KoinContext {
            val httpClient: HttpClient = koinInject()

            setSingletonImageLoaderFactory { context ->
                ImageLoader.Builder(context)
                    .components {
                        // Con tope de tamaño: un adjunto de 200 MB no se baja para una miniatura
                        // (ver [SizeCappedNetworkClient]).
                        add(
                            NetworkFetcher.Factory(
                                networkClient = { SizeCappedNetworkClient(httpClient.asNetworkClient()) },
                            )
                        )
                    }
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .crossfade(true)
                    .build()
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                NextcloudNavHost()
            }
        }
    }
}
