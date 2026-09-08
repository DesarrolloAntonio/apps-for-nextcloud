package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors

/**
 * El panel de atributos de la tarjeta, del lienzo de Claude Design (*04 — Card*): **un solo**
 * contenedor con una fila por atributo, separadas por una línea.
 *
 * Antes cada atributo traía su propia `Card` con cabecera de icono + título en negrita, cuerpo y
 * 16dp de separación con la siguiente: cuatro cajas —etiquetas, asignados, fechas, color— para lo
 * que es un bloque de propiedades. Una fecha sin poner costaba ~110dp de pantalla para decir
 * «+ Add due date», y el color se llevaba una rejilla de once círculos siempre desplegada. En
 * filas, cada atributo ocupa una línea y se edita en un diálogo.
 */
@Composable
fun CardAttributesPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        content = content,
    )
}

/**
 * Una fila del panel: el icono de color, el nombre del atributo en versalitas, su valor debajo y
 * el lápiz a la derecha.
 *
 * El lápiz es sólo la señal de que se puede tocar: **la fila entera** es el objetivo. Con un
 * `IconButton` el área de toque eran 40dp al borde de la pantalla; así son los 300 y pico de la
 * fila, y de paso no hay que separar el texto del botón.
 *
 * [onEdit] a `null` deja la fila como información pura, sin lápiz ni pulsación — que es lo que
 * queda en una tarjeta archivada.
 */
@Composable
fun CardAttributeRow(
    accent: ExpressiveAccent,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    /** Identificador para los E2E; sin él la fila sólo se puede buscar por su texto. */
    testTag: String? = null,
    onEdit: (() -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    val accentColors = accent.colors()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(ExpressiveShape.Squircle.asShape())
                .background(accentColors.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = accentColors.onContainer,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.padding(top = 3.dp)) { value() }
        }

        if (onEdit != null) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "Edit $label",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** El valor de una fila cuando está vacía: «None», «No due date»… */
@Composable
fun CardAttributeEmptyValue(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    )
}

/**
 * La línea entre dos filas, sangrada hasta donde empieza el texto (14 + 40 + 14) para que separe
 * los valores sin cortar la columna de iconos.
 */
@Composable
fun CardAttributeDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp, end = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
