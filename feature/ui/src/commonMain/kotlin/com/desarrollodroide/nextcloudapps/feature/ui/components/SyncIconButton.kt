package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * El botón de sincronizar, con la rueda **girando** mientras sincroniza.
 *
 * AND-759: «el botón de sincronizar… no parece que se anime al pulsar». No lo parecía porque no
 * se animaba: `isSyncing` existía en el estado y hasta como parámetro de
 * `NewsArticlesPaneContent`, pero no llegaba a ningún sitio que lo pintara. Pulsabas y, mientras
 * la petición iba y volvía, la pantalla se quedaba exactamente igual.
 *
 * Además se deshabilita mientras dura: sin eso, tocar dos veces lanzaba dos sincronizaciones.
 *
 * @param count si es > 0 se pinta la burbuja con el número de cambios pendientes.
 */
@Composable
fun SyncIconButton(
    isSyncing: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    count: Int = 0
) {
    val transition = rememberInfiniteTransition(label = "sync")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync-rotation"
    )

    val button: @Composable () -> Unit = {
        FilledIconButton(
            onClick = onClick,
            enabled = !isSyncing,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = modifier
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                // Sentido antihorario: el icono de Material ya "apunta" en ese sentido y girando
                // al revés parece que va marcha atrás.
                modifier = Modifier.rotate(if (isSyncing) -angle else 0f)
            )
        }
    }

    if (count > 0) {
        BadgedBox(badge = { Badge { Text(count.toString()) } }) { button() }
    } else {
        button()
    }
}
