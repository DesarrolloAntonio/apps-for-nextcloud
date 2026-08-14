package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Estilo único para los menús de los "tres puntos" (overflow) de toda la app.
 *
 * El diseño sale de Deck (`CardOptionsMenu` / `BoardDropdownMenu` /
 * `BoardDisplayOptionsMenu`), que era el único con identidad propia mientras
 * Notes, Bookmarks y News usaban el `DropdownMenu` de serie. Vive aquí para que
 * no vuelva a divergir: contenedor de 16.dp de radio, ancho mínimo de 280.dp y
 * cada acción con su icono dentro de un chip de color al 10 %.
 */
object AppMenuAccent {
    val Blue = Color(0xFF2196F3)
    val Green = Color(0xFF4CAF50)
    val Orange = Color(0xFFFF9800)
    val Red = Color(0xFFF44336)
    val Purple = Color(0xFF9C27B0)
    val Teal = Color(0xFF00897B)
    val Grey = Color(0xFF607D8B)
}

private val MenuCornerRadius = 16.dp
private val MenuMinWidth = 280.dp

/**
 * Contenedor del menú. Sustituye a `DropdownMenu` en los overflow menus.
 *
 * Envuelve en un `MaterialTheme` propio porque el popup toma su forma de
 * `shapes.extraSmall`, que no se puede redondear sólo con un `Modifier`.
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    minWidth: androidx.compose.ui.unit.Dp = MenuMinWidth,
    content: @Composable ColumnScope.() -> Unit
) {
    MaterialTheme(
        shapes = MaterialTheme.shapes.copy(
            extraSmall = RoundedCornerShape(MenuCornerRadius)
        )
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            offset = offset,
            modifier = modifier
                .widthIn(min = minWidth)
                // Un `DropdownMenu` se dibuja en su PROPIO `Popup`, y un Popup tiene su propia
                // raíz de composición: la propiedad `testTagsAsResourceId` que `MainActivity` pone
                // en el Box de la app **no llega hasta aquí**. Resultado: los `testTag` de las
                // entradas existían, se veían en pantalla, y UiAutomator no encontraba ni uno —
                // todos los `By.res` fallaban a la vez, igual que si faltara la propiedad global.
                // Pasó el 2026-08-14 con el menú de tarjeta de Deck. Se repite aquí, y con esto
                // vale para todos los menús de la app.
                .exposeTestTags()
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(MenuCornerRadius)
                )
        ) {
            content()
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

/**
 * Una acción del menú: texto a 15.sp + icono en un chip cuadrado de color.
 *
 * @param accent color del icono; el chip usa ese mismo color al 10 %.
 * @param isDestructive pinta el texto en `error` y lo pone en medium.
 * @param badge etiqueta pequeña a la derecha (p. ej. "Permanent").
 * @param trailing control a la derecha (un `Switch` en los menús de opciones).
 */
@Composable
fun AppDropdownMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = AppMenuAccent.Grey,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    badge: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val resolvedAccent = if (isDestructive) MaterialTheme.colorScheme.error else accent
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = text,
                    fontSize = 15.sp,
                    color = if (isDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        Color.Unspecified
                    },
                    fontWeight = if (isDestructive) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (badge != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = badge,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(16.dp))
                    trailing()
                }
            }
        },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            AppMenuIcon(icon = icon, accent = resolvedAccent)
        },
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

/**
 * Item de un menú de selección única (ordenar por…): el chip lleva un check y sólo
 * aparece en la opción activa. Cuando no lo está reserva el hueco para que los
 * textos no bailen.
 */
@Composable
fun AppDropdownMenuSelectableItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Unspecified
                }
            )
        },
        onClick = onClick,
        leadingIcon = {
            if (selected) {
                AppMenuIcon(icon = Icons.Outlined.Check, accent = MaterialTheme.colorScheme.primary)
            } else {
                Spacer(modifier = Modifier.size(32.dp))
            }
        },
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

/** El chip de icono, expuesto para los items que no encajan en `AppDropdownMenuItem`. */
@Composable
fun AppMenuIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = accent
        )
    }
}

/** Separador entre grupos de acciones. */
@Composable
fun AppDropdownMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )
}

/** Cabecera opcional: el nombre de aquello sobre lo que actúa el menú. */
@Composable
fun AppDropdownMenuHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)
    )
}
