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
 * Es la **única** superficie de acciones del tablero en móvil: sustituye a las acciones de la
 * barra superior, que se queda con volver, el título y los avatares.
 *
 * **Por qué el contenedor es nuestro y no [HorizontalFloatingToolbar].** El componente de
 * Material vale para la barra quieta, pero no sabe estirarse: al buscar hay que animar el ANCHO
 * del propio contenedor, y con `AnimatedContent` + `SizeTransform(clip = true)` lo que se anima
 * es un recorte —la pastilla se dibuja ya a ancho completo y el recorte la va destapando—, así
 * que durante todo el morfeo su esquina redonda de la derecha queda fuera y se ve un **corte
 * recto**. Se vio bajando las animaciones a 10× en el emulador.
 *
 * Animando el ancho, la esquina viaja con él y no hay corte. El precio es reimplementar la
 * cáscara (superficie, forma, sombra) y el hueco del FAB, que son cuatro líneas.
 *
 * Va dentro del `bottomBar` del `Scaffold` y no flotando en un `Box`: así el propio Scaffold
 * reserva su altura y **cada columna** —que es su propia lista con scroll— recibe el hueco por
 * abajo. Puesta a flotar, la última tarjeta de cada columna se quedaría debajo.
 */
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
    val actionCount = 2 + (if (onDetailsClick != null) 1 else 0) + (if (overflow != null) 1 else 0)
    // Ancho en reposo calculado, no medido: los iconos son de tamaño fijo, así que sale exacto
    // y evita el fotograma de salto que da medir en la primera composición.
    val restingWidth = (ACTION_SIZE * actionCount) + TOOLBAR_PADDING * 2

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val fullWidth = maxWidth
        val width by animateDpAsState(
            targetValue = if (searching) fullWidth else restingWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "toolbarWidth",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            // El conjunto barra + FAB va centrado: en reposo no ocupa el ancho completo, y con
            // el `Start` por defecto se quedaba pegado a la izquierda con un hueco a la derecha.
            // Al buscar da igual, porque entonces la barra sí llena el ancho.
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                modifier = Modifier
                    .width(width)
                    .height(64.dp)
                    .softShadow(RoundedCornerShape(28.dp)),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                // Sólo el CONTENIDO se cruza; la cáscara es la misma y su ancho es lo que anima.
                Crossfade(targetState = searching, label = "toolbarContent") { isSearching ->
                    if (isSearching) {
                        SearchPillContent(state = searchState, onClose = onCloseSearch)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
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

            // El FAB se va mientras la barra se estira: es su hueco el que se ocupa.
            AnimatedVisibility(
                visible = !searching,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
            ) {
                // El FAB es «añadir lista», no «añadir tarjeta»: cada columna ya lleva su propio
                // «Add card» al final, y un FAB de tarjeta no tendría a qué columna añadirla.
                // Crear lista pide permiso `manage`, así que sin él no hay FAB.
                if (onAddClick != null) {
                    AddStackFab(onClick = onAddClick, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

/**
 * Sombra suave y ancha, en vez de la que sale de `shadowElevation`.
 *
 * La elevación de Material da una sombra corta y gris que a estos radios se ve como un borde
 * sucio. El lienzo usa `0 4px 16px rgba(0,0,0,.16)`: mucho más difusa y mucho menos opaca. Aquí
 * se consigue subiendo la elevación —que es lo que ensancha el desenfoque— y bajándole el alfa a
 * los colores de sombra, que `Modifier.shadow` sí deja tocar (`ambientColor`/`spotColor`, API
 * 28+, y minSdk es 31).
 *
 * `clip = false` no es opcional: recortando, la sombra se corta a sí misma.
 */
private fun Modifier.softShadow(shape: Shape, elevation: Dp = 18.dp): Modifier = this.shadow(
    elevation = elevation,
    shape = shape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.10f),
    spotColor = Color.Black.copy(alpha = 0.20f),
)

private val ACTION_SIZE = 52.dp
private val TOOLBAR_PADDING = 8.dp

@Composable
private fun AddStackFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "fabMorph",
    )
    val fabShape = MorphingShape(ExpressiveShape.Squircle, ExpressiveShape.Clover, morph)
    Box(
        modifier = modifier
            .size(64.dp)
            .softShadow(fabShape, elevation = 14.dp)
            .clip(fabShape)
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
 * El contenido de la barra ya morfeada: lupa, campo y una X que la devuelve a su sitio.
 *
 * Sin cáscara propia — la superficie, la forma y la sombra son las del contenedor de fuera, que
 * es lo único que anima. La X borra el texto **y** cierra: dejándola solo vaciando, no quedaba
 * ninguna forma evidente de recuperar las acciones.
 */
@Composable
private fun SearchPillContent(
    state: TextFieldState,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp),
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
