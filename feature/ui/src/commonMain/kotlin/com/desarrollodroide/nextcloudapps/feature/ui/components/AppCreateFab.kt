package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Botón flotante de "crear", abajo a la derecha. Gemelo Android del `AppFAB` de iOS.
 *
 * AND-51: la acción de crear vivía como un `FilledIconButton` más dentro del `TopAppBar`, donde se
 * confundía con las de sincronizar / filtrar / menú y encima quedaba en la zona peor alcanzable con
 * el pulgar. En Android lo idiomático es un FAB, así que se saca de la barra. **Sólo Android**: en
 * iOS el "+" se queda arriba, que es lo idiomático allí (decisión del usuario, 2026-07-31).
 *
 * Va en el hueco `floatingActionButton` del `Scaffold`, que ya se encarga de la posición y de los
 * insets. Ojo con lo que hay debajo: el contenido tiene que reservar sitio o el FAB tapa el último
 * elemento de la lista — pásale `bottomPadding` al contenido, no al `Scaffold`.
 *
 * @param menu si se pasa, el FAB abre este menú en vez de invocar [onClick] — es el caso de News y
 *   Bookmarks, donde "+" ofrece dos cosas (feed/carpeta, marcador/carpeta).
 */
@Composable
fun AppCreateFab(
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Add,
    onClick: () -> Unit = {},
    menu: @Composable ((expanded: Boolean, onDismiss: () -> Unit) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        FloatingActionButton(
            onClick = { if (menu != null) expanded = true else onClick() },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.semantics { this.contentDescription = contentDescription }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
        // El menú se ancla al Box del FAB, así que se despliega desde la esquina y no desde la
        // barra superior, que es donde estaba antes.
        menu?.invoke(expanded) { expanded = false }
    }
}
