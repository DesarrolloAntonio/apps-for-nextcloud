package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                // El FAB es «añadir lista», no «añadir tarjeta»: cada columna ya lleva su propio
                // «Add card» al final, y un FAB de tarjeta no tendría a qué columna añadirla.
                // Crear lista pide permiso `manage`, así que sin él no hay FAB.
                if (onAddClick != null) {
                    FloatingToolbarDefaults.StandardFloatingActionButton(
                        onClick = onAddClick,
                        modifier = Modifier.testTag("board_action_add_stack"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add list")
                    }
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


@Composable
private fun ToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // QA-A5-08: 46 dp se quedaba **por debajo** del objetivo mínimo de toque de Material 3
    // (48 dp), y `ui.py a11y` lo cazaba en el tablero: dos avisos de diana pequeña.
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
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
    /**
     * F25 (QA 2026-11-13): el uid de cada nombre, para pintar a cada persona con SU color
     * (`userColorHex`), el mismo de sus tarjetas, comentarios e iOS. Antes todos iban en
     * `secondaryContainer` y la misma persona cambiaba de color de una pantalla a otra.
     */
    uids: List<String> = names,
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
                    .background(Color(("FF" + userColorHex(uids.getOrElse(index) { name })).toLong(16))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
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
