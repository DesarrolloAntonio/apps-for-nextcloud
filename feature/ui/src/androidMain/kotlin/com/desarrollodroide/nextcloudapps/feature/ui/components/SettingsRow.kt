package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Cabecera de sección: un icono pequeño en forma de trébol y la etiqueta, ambos en `primary`.
 *
 * Antes era un icono suelto de 20dp; el contenedor de color es lo que hace que la cabecera
 * ancle visualmente el grupo que va debajo en lugar de flotar sobre él.
 */
@Composable
fun SettingsSectionHeader(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(MorphingShape(ExpressiveShape.Clover, ExpressiveShape.Clover, 0f))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Text(
            text = label,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Contenedor de un grupo de ajustes: una sola superficie redondeada con las filas dentro y sin
 * separación entre ellas, en vez de las tarjetas sueltas de antes.
 *
 * `clip` no es decorativo: las filas pintan su fondo al pulsarse de borde a borde, y sin recorte
 * ese fondo se saldría por las esquinas del grupo.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 32.dp)
            .clip(RoundedCornerShape(32.dp))
            // Un escalón por encima del `surfaceContainerLow` del lienzo: en la paleta terracota
            // clara ese tono se confunde con el fondo y el grupo dejaba de leerse como grupo.
            .background(MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

/**
 * Una fila de ajuste: icono en forma expresiva, título, subtítulo y lo que vaya a la derecha
 * (un chevron, un interruptor, una etiqueta).
 *
 * El icono cambia de forma al pulsar, igual que las baldosas de Home, y la fila entera se tiñe
 * de `surfaceContainerHigh` mientras dura el toque; entre las dos cosas la fila no necesita
 * ripple, que sobre un grupo recortado se ve peor.
 *
 * [onClick] a `null` deja la fila como información pura, sin resaltado ni foco — que es lo que
 * son la cuenta y la versión.
 */
@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /**
     * Identificadores para los E2E, que necesitan apuntar al título y al subtítulo **por
     * separado** (`SettingsAccountE2ETest` compara usuario y servidor uno a uno). El tag de la
     * fila entera no vale: al fusionar la semántica los dos textos salen en el mismo nodo.
     */
    titleTestTag: String? = null,
    subtitleTestTag: String? = null,
    /**
     * Cuántas líneas admite el subtítulo. Dos para lo normal; alguna explicación de verdad
     * —cómo se despliega una carpeta, por ejemplo— necesita más, y recortarla a dos la deja a
     * medias.
     */
    subtitleMaxLines: Int = 2,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    onClick: (() -> Unit)? = null,
    /**
     * Si la fila ES un interruptor, su estado. Entonces la fila entera se anuncia como *switch*
     * con su nombre y su estado, y el `Switch` de [trailing] va con `onCheckedChange = null`.
     * Antes eran dos objetivos para la misma acción y el interruptor, sin nombre, TalkBack lo leía
     * como «switch, off» a secas (QA-A1-07).
     */
    toggled: Boolean? = null,
    danger: Boolean = false,
    showDivider: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "rowMorph",
    )
    val rowBackground by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 150),
        label = "rowBackground",
    )

    val iconContainer = if (danger) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val onIconContainer = if (danger) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null && toggled != null) {
                        Modifier.toggleable(
                            value = toggled,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Switch,
                            onValueChange = { onClick() },
                        )
                    } else if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .background(rowBackground)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(MorphingShape(restShape, pressShape, morph))
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = onIconContainer,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp)
            ) {
                Text(
                    text = title,
                    modifier = if (titleTestTag != null) Modifier.testTag(titleTestTag) else Modifier,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = if (danger) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .then(
                                if (subtitleTestTag != null) Modifier.testTag(subtitleTestTag)
                                else Modifier
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (trailing != null) {
                Box(contentAlignment = Alignment.Center) { trailing() }
            }
        }

        if (showDivider) {
            // Sangrado hasta donde acaba el icono (18 + 48 + 16), para que la línea separe los
            // textos y no corte la columna de iconos por la mitad.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 82.dp, end = 18.dp)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}
