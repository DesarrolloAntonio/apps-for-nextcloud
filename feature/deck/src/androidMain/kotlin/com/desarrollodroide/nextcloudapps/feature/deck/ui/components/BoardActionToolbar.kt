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
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * Barra de acciones flotante del tablero, del lienzo de Claude Design (*03 — Board*).
 *
 * Usa el componente de verdad: [HorizontalFloatingToolbar] de Material 3 Expressive, con su
 * ranura para el FAB. La primera versión se escribió a mano (un `Surface` con una fila de
 * iconos y un `Box` de FAB al lado) por no haber mirado si existía — existe, y así se heredan
 * el colapso al hacer scroll, los colores y el encaje del FAB en vez de reinventarlos.
 *
 * Es la **única** superficie de acciones del tablero en móvil: sustituye a las acciones de la
 * barra superior, que se queda con volver, el título y los avatares. Antes había acciones en
 * tres sitios —barra superior, ⋮ de opciones de vista y el buscador fijo de abajo— y nada
 * decía cuál iba dónde.
 *
 * Va dentro del `bottomBar` del `Scaffold` y no flotando en un `Box`: así el propio Scaffold
 * reserva su altura y **cada columna** —que es su propia lista con scroll— recibe el hueco por
 * abajo. Puesta a flotar, la última tarjeta de cada columna se quedaría debajo.
 *
 * En panel ancho no se usa: ahí las acciones vuelven arriba, donde hay sitio de sobra.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoardActionToolbar(
    /** `true` = la barra está morfeada en buscador. */
    searching: Boolean,
    searchState: TextFieldState,
    onCloseSearch: () -> Unit,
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
        // El buscador no aparece ENCIMA de la barra: la barra **se estira** hasta convertirse en
        // él. El `SizeTransform` con muelle es lo que hace el morfeo — el contenedor crece del
        // ancho de los iconos al ancho completo y va recortando, así que se lee como una sola
        // pieza que cambia de forma y no como dos barras apiladas.
        AnimatedContent(
            targetState = searching,
            transitionSpec = {
                (fadeIn(tween(200, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                    .using(
                        SizeTransform(clip = true) { _, _ ->
                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                        }
                    )
            },
            label = "toolbarSearchMorph",
        ) { isSearching ->
            if (isSearching) {
                SearchPill(state = searchState, onClose = onCloseSearch)
            } else {
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                // El FAB es «añadir lista», no «añadir tarjeta»: cada columna ya lleva su propio
                // «Add card» al final, y un FAB de tarjeta no tendría a qué columna añadirla.
                // Crear lista pide permiso `manage`, así que sin él no hay FAB en vez de un
                // botón que va a fallar.
                if (onAddClick != null) {
                    FloatingToolbarDefaults.StandardFloatingActionButton(onClick = onAddClick) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add list")
                    }
                }
            },
            // Sin `fillMaxWidth`: con FAB, el componente mide la barra restándole el ancho del
            // FAB, y forzándola al ancho completo esa resta se va en negativo y revienta con
            // «maxWidth must be >= than minWidth» (visto en el emulador).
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
}

/**
 * La barra ya morfeada: lupa, campo y una X que la devuelve a su sitio.
 *
 * La X borra el texto **y** cierra: dejarla solo vaciando obligaba a un segundo toque en otro
 * sitio para recuperar las acciones, y no había ninguno evidente.
 */
@Composable
private fun SearchPill(
    state: TextFieldState,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) {
                    Text(
                        text = "Search cards and lists",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    state = state,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("board_search_field"),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
            IconButton(
                onClick = {
                    state.clearText()
                    onClose()
                },
                modifier = Modifier.testTag("board_search_close"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
