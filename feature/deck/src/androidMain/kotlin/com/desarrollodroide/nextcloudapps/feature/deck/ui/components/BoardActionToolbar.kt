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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * Barra de acciones flotante del tablero, del lienzo de Claude Design (*03 — Board*).
 *
 * Es la **única** superficie de acciones del tablero en móvil: sustituye a las acciones de la
 * barra superior, que se queda con volver, el título y los avatares. Antes había acciones en tres
 * sitios —barra superior, ⋮ de opciones de vista y el buscador fijo de abajo— y nada decía cuál
 * iba dónde.
 *
 * Va en el `bottomBar` del `Scaffold` a propósito, y no flotando en un `Box`: así el propio
 * Scaffold reserva su altura y **cada columna** —que es su propia lista con scroll— recibe el
 * hueco por abajo. Puesta a flotar, la última tarjeta de cada columna se quedaría debajo.
 *
 * En panel ancho no se usa: ahí las acciones vuelven arriba, donde hay sitio de sobra.
 */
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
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

        // El FAB es «añadir lista», no «añadir tarjeta»: cada columna ya lleva su propio
        // «Add card» al final, y un FAB de tarjeta no tendría a qué columna añadirla. Crear
        // lista pide permiso `manage`, así que sin él no hay FAB en vez de un botón que falla.
        if (onAddClick != null) {
            AddStackFab(onClick = onAddClick)
        }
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

@Composable
private fun AddStackFab(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "fabMorph",
    )

    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(MorphingShape(ExpressiveShape.Squircle, ExpressiveShape.Clover, morph))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("board_action_add_stack"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "Add list",
            modifier = Modifier.size(30.dp),
            tint = MaterialTheme.colorScheme.onPrimary,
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
