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
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import org.koin.compose.koinInject

/**
 * El favicon de un marcador, el que guarda el propio Nextcloud Bookmarks
 * (`GET …/bookmark/{id}/favicon`, el mismo que pinta la web). Hasta ahora las tarjetas sólo
 * dibujaban la inicial del dominio: la API y el repositorio ya lo pedían, pero nadie lo usaba
 * (BOOKMARKS_STATUS, «Preview de página + favicon»).
 *
 * Mientras carga, si el servidor no tiene favicon o sin red y sin caché, se queda [fallback] (la
 * inicial de siempre). Sólo se quita cuando la imagen ha llegado, así que un favicon transparente
 * nunca sale encima de la letra.
 *
 * Los marcadores creados sin conexión llevan id negativo hasta que suben: el servidor aún no los
 * conoce y no se pide nada. Sin `return` a mitad: el mismo árbol para todos los casos, también
 * cuando un marcador pasa de id negativo a real al sincronizar.
 */
@Composable
internal fun BookmarkFavicon(
    bookmarkId: Int,
    modifier: Modifier = Modifier,
    imageSize: Dp = 24.dp,
    fallback: @Composable () -> Unit
) {
    // En los @Preview no hay Koin. No cambia en ejecución, así que la llamada condicional es estable.
    val session: NextcloudNetworkSession? = if (LocalInspectionMode.current) null else koinInject()
    val url = remember(session, bookmarkId) {
        val baseUrl = session?.getSessionInfo()?.baseUrl?.trimEnd('/').orEmpty()
        if (bookmarkId <= 0 || baseUrl.isBlank()) {
            null
        } else {
            "$baseUrl/index.php/apps/bookmarks/public/rest/v2/bookmark/$bookmarkId/favicon"
        }
    }
    val authHeader = remember(session) { session?.getAuthHeader().orEmpty() }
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
