package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Una etiqueta que sólo se lee.
 *
 * QA-A3-09: estas etiquetas eran `AssistChip(onClick = { })` en la hoja de detalle y en los
 * diálogos de crear y editar: TalkBack las anunciaba como **botones**, se podían enfocar y pulsar,
 * y no hacían nada. Pintarlas como lo que son —texto— las deja legibles sin prometer una acción
 * que no existe.
 */
@Composable
internal fun EtiquetaChip(texto: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
    ) {
        Text(
            text = texto,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
