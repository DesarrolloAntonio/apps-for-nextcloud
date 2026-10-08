package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.cardReferenceOf

/**
 * Alto de la tira. Tiene que dar para dos líneas de título + dos de descripción + el dominio:
 * con 104dp iOS recortaba el título a media palabra en vez de pasar a la segunda línea.
 */
private val PreviewHeight = 124.dp

/** Ancho de la miniatura. La web le da bastante más, pero ahí sobra sitio y en un móvil no. */
private val ThumbWidth = 124.dp

/**
 * La vista previa del enlace que la tarjeta lleva en el título, como la de la web en la cabecera
 * del diálogo de detalle: miniatura, título de la página, descripción y dominio. Al tocarla, abre.
 *
 * No pinta nada si la tarjeta no lleva enlace resuelto — que es la mayoría.
 *
 * **La miniatura la sirve Nextcloud, no la web enlazada**: `thumb` viene como
 * `…/index.php/core/references/preview/<hash>`, o sea que va con la sesión y necesita la cabecera
 * de autenticación, igual que los adjuntos. Por eso `AuthenticatedAsyncImage` y no una carga pelada.
 */
@Composable
fun CardLinkPreview(
    card: Card,
    authHeader: String,
    modifier: Modifier = Modifier
) {
    val reference = remember(card.referenceData) { cardReferenceOf(card.referenceData) } ?: return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            // La altura fija es para la miniatura. Sin ella, la tarjeta se ajusta al texto: con
            // `height` a secas un enlace sin og:image dejaba un hueco vacío debajo del dominio
            // (CARD-11, autopass 2026-10-07).
            .then(if (reference.imageUrl != null) Modifier.height(PreviewHeight) else Modifier)
            // `openUrl` (core/common) y no `uriHandler.openUri`: la URL sale de una tarjeta que
            // puede haber escrito cualquiera, y allí está la allowlist http/https (O5-P0-3).
            .clickable { openUrl(reference.link) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            reference.imageUrl?.let { thumb ->
                AuthenticatedAsyncImage(
                    url = thumb,
                    contentDescription = null,
                    authToken = authHeader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(ThumbWidth)
                        .fillMaxHeight(),
                    // Sin ruido mientras carga: la tira ya tiene su hueco reservado, y un aspa de
                    // error donde debería ir una miniatura queda peor que un espacio en blanco.
                    showLoadingIndicator = false,
                    showErrorIcon = false
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = reference.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                reference.description?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = hostOf(reference.link),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * El dominio, que es lo que la web enseña debajo de la descripción.
 *
 * No sube a `core/model` a posta: en Swift esto es `URL.host`, que ya lo hace mejor, y añadir una
 * función al framework obligaría a un enlace de Kotlin/Native de ~15 minutos para no ganar nada.
 */
private fun hostOf(link: String): String =
    link.substringAfter("://")
        .substringBefore('/')
        .substringBefore(':')
        .removePrefix("www.")
