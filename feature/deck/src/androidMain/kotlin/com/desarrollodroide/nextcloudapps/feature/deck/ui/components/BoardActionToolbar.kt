package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * Barra de acciones flotante del tablero, del lienzo de Claude Design (*03 — Board*).
 *
 * Usa el componente nativo [HorizontalFloatingToolbar] con su ranura de FAB, no una cáscara
 * propia: así vienen de la librería los colores, el encaje del FAB y su comportamiento, en vez
 * de reinventarlos.
 *
 * Es la **única** superficie de acciones del tablero en móvil: sustituye a las acciones de la
 * barra superior, que se queda con volver, el título y los avatares. El buscador NO se hace
 * aquí: aparece encima, animado (ver `BoardSearchInputBar`). Se intentó morfear la propia barra
 * en buscador, pero eso obliga a animar su ancho y este componente no sabe.
 *
 * Va dentro del `bottomBar` del `Scaffold` y no flotando en un `Box`: así el propio Scaffold
 * reserva su altura y **cada columna** —que es su propia lista con scroll— recibe el hueco por
 * abajo. Puesta a flotar, la última tarjeta de cada columna se quedaría debajo.
 *
 * ⚠️ Nada de `fillMaxWidth` aquí: con FAB, el componente mide la barra restándole el ancho del
 * FAB, y forzada al ancho completo esa resta sale negativa y revienta con «maxWidth must be >=
 * than minWidth».
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoardActionToolbar(
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
    activeFiltersCount: Int,
    onAddClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onDetailsClick: (() -> Unit)? = null,
    /** El ⋮ de opciones de vista, que trae su propio menú desplegable. */
    overflow: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        SoftShadow(shape = FloatingToolbarDefaults.ContainerShape) {
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                // El FAB es «añadir lista», no «añadir tarjeta»: cada columna ya lleva su propio
                // «Add card» al final, y un FAB de tarjeta no tendría a qué columna añadirla.
                // Crear lista pide permiso `manage`, así que sin él no hay FAB.
                if (onAddClick != null) {
                    AddListFab(onClick = onAddClick)
                }
            },
        ) {
            ToolbarAction(
                icon = Icons.Outlined.Search,
                label = "Search cards and lists",
                onClick = onSearchClick,
                modifier = Modifier.testTag("board_action_search"),
            )
            BadgedBox(
                badge = {
                    if (activeFiltersCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text(activeFiltersCount.toString()) }
                    }
                }
            ) {
                ToolbarAction(
                    icon = Icons.Outlined.FilterList,
                    label = "Filters",
                    onClick = onFilterClick,
                    modifier = Modifier.testTag("board_action_filter"),
                )
            }
            if (onDetailsClick != null) {
                ToolbarAction(
                    icon = Icons.Outlined.Info,
                    label = "Board details",
                    onClick = onDetailsClick,
                    modifier = Modifier.testTag("board_action_details"),
                )
            }
            overflow?.invoke()
        }
        }
    }
}


/** La forma del FAB de la barra: se fija para poder darle la sombra con esa misma silueta. */
private val FAB_SHAPE = RoundedCornerShape(20.dp)

/**
 * El FAB de la barra, a mano en vez de `FloatingToolbarDefaults.StandardFloatingActionButton`.
 *
 * No es capricho: ese componente no deja tocar su elevación (sólo su forma), así que su sombra
 * corta seguía dibujándose **debajo** de la suave que le poníamos por fuera. Quedaban dos
 * sombras superpuestas —un reborde oscuro pegado a la silueta y un halo ancho alrededor— y al
 * lado de la barra, que sí tiene una sola, se notaba. Ampliado en el emulador se ve claramente.
 *
 * Va en la ranura `floatingActionButton` de la barra, que es una ranura: acepta cualquier
 * composable. Se conservan el tamaño, la forma y los colores del original.
 */
@Composable
private fun AddListFab(onClick: () -> Unit) {
    SoftShadow(shape = FAB_SHAPE) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(56.dp)
            .testTag("board_action_add_stack"),
        shape = FAB_SHAPE,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, contentDescription = "Add list")
        }
    }
    }
}

/**
 * Sombra suave: una copia de la silueta, negra y translúcida, desplazada y **desenfocada**.
 *
 * No usa `Modifier.shadow` a propósito. La sombra de elevación de Android la calcula el sistema
 * a partir de una luz virtual, así que depende del **tamaño** del elemento y de **dónde esté**
 * en la pantalla: la barra (unos 460×64dp) y el FAB (56×56dp) nunca proyectan la misma con la
 * misma elevación. Se vio ampliando el emulador — la del FAB salía más corta y más dura por
 * mucho que se igualasen los parámetros.
 *
 * Dibujándola nosotros, los dos elementos reciben exactamente el mismo desplazamiento, el mismo
 * radio de desenfoque y el mismo alfa, y entonces sí coinciden. `BlurredEdgeTreatment.Unbounded`
 * deja que el desenfoque se salga de los límites, que es lo que hace que se vea como una sombra
 * y no como un rectángulo con los bordes lavados. `Modifier.blur` pide API 31 y minSdk es 31.
 */
@Composable
private fun SoftShadow(
    shape: Shape,
    modifier: Modifier = Modifier,
    offsetY: Dp = 5.dp,
    blurRadius: Dp = 14.dp,
    alpha: Float = 0.16f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = offsetY)
                .blur(blurRadius, BlurredEdgeTreatment.Unbounded)
                .background(Color.Black.copy(alpha = alpha), shape)
        )
        content()
    }
}

@Composable
private fun ToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier.size(46.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Los miembros del tablero, apilados, en la barra superior — del lienzo (*03 — Board*).
 *
 * Sale de `Board.users`, que ya llega con el tablero. Sin foto: Deck devuelve `displayName` y
 * `uid`, así que se pinta la inicial. Se enseñan como mucho [max] y el resto va en un «+N»,
 * porque en un tablero muy compartido la fila de avatares se comería el ancho del título.
 */
@Composable
fun BoardMemberAvatars(
    names: List<String>,
    modifier: Modifier = Modifier,
    max: Int = 3,
) {
    if (names.isEmpty()) return
    val shown = names.take(max)
    val rest = names.size - shown.size

    Row(modifier = modifier) {
        shown.forEachIndexed { index, name ->
            Box(
                modifier = Modifier
                    .then(if (index == 0) Modifier else Modifier.padding(start = 0.dp))
                    .offset(x = (-9 * index).dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        if (rest > 0) {
            Box(
                modifier = Modifier
                    .offset(x = (-9 * shown.size).dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$rest",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
