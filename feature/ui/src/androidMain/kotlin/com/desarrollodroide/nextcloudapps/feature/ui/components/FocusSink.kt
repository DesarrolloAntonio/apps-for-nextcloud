package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * Absorbe el foco inicial del pane para que no se lo lleve un campo de texto.
 *
 * AND-749 / AND-678 / AND-50. Cuando el scaffold adaptativo engancha un pane, el sistema pide el
 * foco al `ComposeView` y éste se lo da al primer objetivo enfocable que encuentra. Si ese objetivo
 * es el `TextField` del buscador —que vive arriba del todo, en la barra— Compose abre el teclado
 * solo por entrar en la pantalla.
 *
 * `ClearFocusOnEntry` no evitaba eso: lo DESHACÍA. Dejaba que el campo tomase el foco y escondía el
 * teclado cinco veces en 500 ms, que es exactamente el «sale el teclado y se quita rápidamente» del
 * informe. En un móvil lento (Galaxy A32) se ve; en el emulador no se reproducía.
 *
 * Confirmado empíricamente el 2026-07-31: quitando la barra de búsqueda de Bookmarks el teclado
 * dejó de salir. Esto pone un objetivo enfocable ANTES del campo para que la captura automática
 * caiga ahí, sin quitar el buscador. Tocar el campo sigue enfocándolo con normalidad.
 *
 * Colócalo como PRIMER hijo del contenido del pane (dentro del `topBar`, antes de la barra).
 * Mide 1 dp y se oculta a accesibilidad: no es un control, es un pararrayos.
 */
@Composable
fun FocusSink(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(1.dp)
            .clearAndSetSemantics { }
            .focusable()
    )
}
