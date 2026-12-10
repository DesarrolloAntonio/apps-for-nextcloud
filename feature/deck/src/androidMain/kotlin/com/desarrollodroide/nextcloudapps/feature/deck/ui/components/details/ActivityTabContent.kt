package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.deck.Activity

@Composable
fun ActivityTabContent(
    /**
     * Lo que va ENCIMA del contenido de la pestaña —cabecera, acción principal y las propias
     * pestañas— pintado DENTRO del scroll de ésta.
     *
     * No es un capricho de estructura: si la cabecera vive fuera, se queda clavada y sólo se
     * desplaza el trozo de abajo, que en un móvil es una ventanita. Metiéndola aquí, la página
     * se desplaza entera y la cabecera se va hacia arriba, como en el lienzo. Cada pestaña tiene
     * su propio scroll, así que cada una tiene que pintarla.
     */
    header: @Composable () -> Unit = {},
    /**
     * El scroll de la pestaña, desde fuera: así cada pestaña conserva su posición al cambiar a otra
     * y volver (antes se creaba aquí y volvía arriba del todo; autopass 2026-10-07).
     */
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    activities: List<Activity>,
    isLoading: Boolean,
    /** F45: la carga falló; vacío no significa «no hay». */
    loadFailed: Boolean = false
) {
    // Una sola lista con la cabecera de primero. Los estados —cargando, sin actividad— van
    // dentro y no en un `return` temprano: saliendo antes, la pantalla se quedaba sin cabecera,
    // sin pestañas y sin flecha de volver.
    LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
        item { header() }

        when {
            isLoading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            activities.isEmpty() -> item { EmptyActivityState(loadFailed) }
            else -> {
                item {
                    Text(
                        text = "Recent activity",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                    )
                }

                itemsIndexed(
                    items = activities,
                    key = { _, activity -> activity.activityId }
                ) { index, activity ->
                    ActivityItem(
                        activity = activity,
                        isLast = index == activities.lastIndex,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .animateItem()
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyActivityState(loadFailed: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (loadFailed) "Couldn't load activity" else "No activity yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (loadFailed) "Check your connection and open this tab again" else "Board activity will appear here",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * Una entrada de la línea de tiempo: la forma de trébol con el icono de lo que pasó, la línea que
 * la une con la siguiente, y al lado lo que se hizo y cuándo.
 *
 * Era una **tarjeta por entrada** con avatar redondo, la frase del servidor, el usuario, la hora y
 * —otra vez— el nombre de la tarjeta en la que ya estamos: seis actividades eran seis cajas
 * apiladas repitiendo «DETAIL_370893». El lienzo (*04 — Card*) lo dibuja como una línea de tiempo,
 * que es lo que es: una cosa detrás de otra.
 *
 * El icono sale de lo que dice la frase, no de un campo del servidor: la API manda `icon` como URL
 * y `type` como «deck» a secas, así que ninguno de los dos distingue comentar de mover.
 */
@Composable
private fun ActivityItem(
    activity: Activity,
    isLast: Boolean,
    modifier: Modifier = Modifier
) {
    val cuando = remember(activity.datetime) { DateUtils.formatRelativeTime(activity.datetime) }
    val icono = remember(activity.subject) { activityIcon(activity.subject) }

    // `IntrinsicSize.Min` para que la columna de la izquierda sepa lo que mide el texto de la
    // derecha: sin ello el `weight(1f)` de la línea vale cero —no hay alto que repartir— y la
    // línea de tiempo se queda en una fila de iconos sueltos.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(ExpressiveShape.Clover.asShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icono,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .width(2.dp)
                        .weight(1f)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, top = 6.dp, bottom = if (isLast) 0.dp else 20.dp)
        ) {
            // La frase del servidor ya nombra a quien lo hizo («You have…», «<usuario> has…»),
            // así que la línea aparte con el usuario sobraba. Y el nombre de la tarjeta también:
            // estamos DENTRO de ella.
            Text(
                text = remember(activity.subject) { trimCardContext(activity.subject) },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (cuando.isNotBlank()) {
                Text(
                    text = cuando,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Quita de la frase el «… in list X on board Y» del final.
 *
 * El servidor manda la actividad pensada para un muro global, donde hace falta decir de qué
 * tablero habla. Aquí ya estamos DENTRO de esa tarjeta, así que las seis entradas repetían la
 * misma coletilla y el texto se iba a tres líneas para decir lo mismo.
 */
private fun trimCardContext(subject: String): String =
    subject
        .replace(Regex("\\s+in list .+? on board .+$"), "")
        .replace(Regex("\\s+on board .+$"), "")
        .trim()

/** Qué icono le toca a una actividad, deducido de su propia frase. */
private fun activityIcon(subject: String): ImageVector {
    val s = subject.lowercase()
    return when {
        "comment" in s -> Icons.Outlined.ChatBubbleOutline
        "attachment" in s || "file" in s -> Icons.Outlined.AttachFile
        "due date" in s -> Icons.Outlined.Event
        "label" in s -> Icons.AutoMirrored.Outlined.Label
        "description" in s -> Icons.AutoMirrored.Outlined.Notes
        "done" in s -> Icons.Outlined.Check
        "moved" in s -> Icons.AutoMirrored.Outlined.DriveFileMove
        "created" in s -> Icons.Outlined.Add
        "renamed" in s || "title" in s -> Icons.Outlined.Edit
        "archiv" in s -> Icons.Outlined.Archive
        "assign" in s -> Icons.Outlined.Group
        else -> Icons.Outlined.Bolt
    }
}
