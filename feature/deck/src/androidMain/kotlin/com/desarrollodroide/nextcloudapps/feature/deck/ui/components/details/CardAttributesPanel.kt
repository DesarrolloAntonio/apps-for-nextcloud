package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape

/**
 * El panel de atributos de la tarjeta, del lienzo de Claude Design (*04 — Card*): **un solo**
 * contenedor con una fila por atributo.
 *
 * Antes cada atributo traía su propia `Card` con cabecera de icono + título en negrita, cuerpo y
 * 16dp de separación con la siguiente: cuatro cajas —etiquetas, asignados, fechas, color— para lo
 * que es un bloque de propiedades. Una fecha sin poner costaba ~110dp de pantalla para decir
 * «+ Add due date», y el color se llevaba una rejilla de once círculos siempre desplegada. En
 * filas, cada atributo ocupa una línea y se edita en un diálogo.
 *
 * Y lo que **no tiene valor no ocupa una fila**: se va al montón de chips del final
 * ([CardAttributeChip]). Una fila entera —icono de 44dp, título en versalitas y «No start date»
 * en gris— para decir que algo está vacío gasta lo mismo que para decir algo.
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
 * Una fila del panel: el icono, el nombre del atributo en versalitas, su valor debajo y el lápiz
 * a la derecha.
 *
 * El lápiz es sólo la señal de que se puede tocar: **la fila entera** es el objetivo. Con un
 * `IconButton` el área de toque eran 40dp al borde de la pantalla; así son los 300 y pico de la
 * fila, y de paso no hay que separar el texto del botón.
 *
 * Todos los iconos van del **mismo tono** (`secondaryContainer`). Cada atributo tuvo el suyo
 * —rosa, cielo, coral, salvia, lila—, y con cuatro o cinco filas seguidas el panel parecía un
 * muestrario: el color prometía un significado que no tenía. Quien identifica el atributo es el
 * icono; el color se reserva para lo que sí lo usa —las etiquetas, el color de la tarjeta—.
 *
 * La **forma sí cambia** por atributo, como en el lienzo. No es la misma discusión que el color:
 * el color significa algo en otra parte de esta pantalla —las etiquetas, el color de la tarjeta—,
 * así que teñir el icono prometía un vínculo que no existía; la forma no codifica nada más aquí,
 * y da una segunda pista para reconocer la fila de un vistazo. Y morfea al pulsar, como las filas
 * de Ajustes y las tarjetas del tablero.
 *
 * [onEdit] a `null` deja la fila como información pura, sin lápiz ni pulsación — que es lo que
 * queda en una tarjeta archivada.
 */
@Composable
fun CardAttributeRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    /** Identificador para los E2E; sin él la fila sólo se puede buscar por su texto. */
    testTag: String? = null,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    onEdit: (() -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "attrMorph",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(
                if (onEdit != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onEdit,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(MorphingShape(restShape, pressShape, morph))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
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
            Box(modifier = Modifier.padding(top = 4.dp)) { value() }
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

/**
 * El título del montón de acciones: «ADD TO CARD».
 *
 * Sin él los chips quedaban colgando debajo de las filas sin decir de qué van; con él se lee que
 * ahí está lo que la tarjeta **todavía no tiene**.
 */
@Composable
fun CardAttributeActionsLabel(modifier: Modifier = Modifier) {
    Text(
        text = "ADD TO CARD",
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Un atributo **sin valor**: un botón de contorno con un **+** y lo que va a añadir.
 *
 * Es la mitad de alto que una fila y va en línea con los demás vacíos, así que una tarjeta recién
 * creada —sin fecha, sin inicio, sin color— cuesta una línea de botones en vez de tres filas
 * diciendo «No due date», «No start date», «None».
 *
 * Llevaba el icono del propio atributo y el texto en gris, y así se leía como una etiqueta de algo
 * que ya está puesto. Con el **+** delante, el texto en primario y el contorno fuerte se lee como
 * lo que es: **una acción**. Es lo que pide el lienzo revisado (*04 — Card*).
 */
@Composable
fun CardAttributeChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
