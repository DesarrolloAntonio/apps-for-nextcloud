package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * El título de una sección de una barra lateral —«QUICK ACCESS», «FOLDERS», «CATEGORIES»—, del
 * lienzo de Claude Design (*07/09*).
 *
 * Existe porque las tres pantallas que lo necesitaban lo escribían cada una a su manera: Bookmarks
 * con `titleSmall` en primario, Notes igual pero con otro margen, y News con `titleMedium`
 * `SemiBold` en `onSurface` —tres tamaños, dos colores y tres separaciones para lo mismo—. En
 * versalitas y pequeño no compite con las filas que encabeza, que es lo que hacía el de News:
 * pesaba tanto como los propios filtros.
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 6.dp, top = 8.dp, bottom = 10.dp),
    )
}
