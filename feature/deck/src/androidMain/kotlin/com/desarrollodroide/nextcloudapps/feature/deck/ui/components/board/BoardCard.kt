package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.utils.countOf
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape
import com.desarrollodroide.nextcloudapps.model.deck.Board

/**
 * Formas expresivas que se reparten los tableros, y a la que morfea cada una al pulsar.
 *
 * El lienzo de Claude Design le asigna una forma a mano a cada tablero; aquí se elige por el `id`,
 * que es estable, para que un tablero conserve SU forma entre sesiones y entre dispositivos.
 * `absoluteValue` no vale con `Int.MIN_VALUE`, y los tableros creados sin red llevan id negativo
 * (`Board.createLocal`), así que se usa el resto en positivo.
 */
private val BOARD_SHAPES = listOf(
    ExpressiveShape.Clover to ExpressiveShape.Squircle,
    ExpressiveShape.Cookie to ExpressiveShape.Circle,
    ExpressiveShape.Flower to ExpressiveShape.Clover,
    ExpressiveShape.Burst to ExpressiveShape.Flower,
    ExpressiveShape.Sunny to ExpressiveShape.Burst,
    ExpressiveShape.Pentagon to ExpressiveShape.Circle,
    ExpressiveShape.Diamond to ExpressiveShape.Squircle,
    ExpressiveShape.Squircle to ExpressiveShape.Cookie,
)

private fun shapesFor(boardId: Int): Pair<ExpressiveShape, ExpressiveShape> =
    BOARD_SHAPES[((boardId % BOARD_SHAPES.size) + BOARD_SHAPES.size) % BOARD_SHAPES.size]

/**
 * Qué color de contenido va encima de [background].
 *
 * El color del tablero lo elige el usuario en Nextcloud y puede ser cualquier hex —incluido un
 * amarillo sobre el que el blanco no se lee—, así que se decide por luminancia en vez de fijar uno.
 */
private fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF231917) else Color.White

/**
 * Fila de tablero, rediseño Material 3 Expressive del lienzo de Claude Design (*02 — Deck Boards*).
 *
 * Deja de ser una `Card` con un icono tintado: ahora el color del tablero **llena** una forma
 * expresiva, que es lo que hace la lista reconocible de un vistazo (el color lo pone el usuario en
 * Nextcloud, y aquí por fin se ve). Al pulsar, la forma morfea a su pareja y el radio de la fila se
 * expande de 28 a 48dp.
 */
@Composable
fun BoardCard(
    board: Board,
    onClick: () -> Unit,
    onMenuClick: ((BoardMenuAction) -> Unit)? = null,
    isArchived: Boolean = false,
    hasPendingSync: Boolean = false,
    isSelected: Boolean = false,
    archivedMeta: String? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val (restShape, pressShape) = remember(board.id) { shapesFor(board.id) }
    val boardColor = ColorUtils.parseColorString(board.color)

    val bounce = spring<Float>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
    val morph by animateFloatAsState(if (pressed) 1f else 0f, bounce, label = "boardMorph")
    val radius by animateDpAsState(
        targetValue = if (pressed) 48.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "boardRadius",
    )
    val rowBackground by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
            // `surfaceContainerLow` es lo que pide el lienzo, pero en la paleta terracota clara
            // eso es #FFF1ED sobre un fondo #FFF8F6: medido en el emulador, las filas
            // desaparecían. Un escalón más arriba las separa sin oscurecer el modo oscuro.
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "boardRowBackground",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(rowBackground)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MorphingShape(restShape, pressShape, morph))
                // Archivado no cambia de forma ni de color, sólo se apaga: sigue siendo el mismo
                // tablero y hay que reconocerlo al restaurarlo.
                .background(if (isArchived) boardColor.copy(alpha = 0.45f) else boardColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.ViewKanban,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = contentColorOn(boardColor).copy(alpha = if (isArchived) 0.7f else 1f),
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = board.title,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isArchived) 0.7f else 1f),
                // El título de un tablero es el contenido: envuelve a dos líneas, no se recorta.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (archivedMeta != null) {
                    Text(
                        text = archivedMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = countOf(board.users.size, "member"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (hasPendingSync) {
                    Spacer(modifier = Modifier.width(8.dp))
                    // El lienzo pinta un número aquí; la app sólo sabe SI hay cambios pendientes,
                    // no cuántos (`hasPendingSync` es un booleano), así que va sin cifra.
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = "Not synchronized",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Pending",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }

        if (onMenuClick != null) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Board menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                BoardDropdownMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    onMenuAction = onMenuClick,
                    isArchived = isArchived,
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardCardArchivedPreview() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoardArchived,
            onClick = {},
            onMenuClick = {},
            isArchived = true,
            archivedMeta = "Archived 12 Mar",
        )
    }
}

@Preview
@Composable
fun BoardCardPreview() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoard,
            onClick = {},
            onMenuClick = {},
        )
    }
}

@Preview
@Composable
fun BoardCardWithPendingSyncPreview() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoard,
            onClick = {},
            onMenuClick = {},
            hasPendingSync = true,
        )
    }
}

@Preview
@Composable
fun BoardCardPreviewNoMenu() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoard,
            onClick = {},
        )
    }
}

@Preview
@Composable
fun BoardCardPreviewWithUsers() {
    MaterialTheme {
        BoardCard(
            board = DeckPreviewData.sampleBoard.copy(
                users = listOf(
                    DeckPreviewData.sampleOwner,
                    DeckPreviewData.sampleOwner2,
                    DeckPreviewData.sampleOwner3,
                )
            ),
            onClick = {},
            onMenuClick = {},
        )
    }
}
