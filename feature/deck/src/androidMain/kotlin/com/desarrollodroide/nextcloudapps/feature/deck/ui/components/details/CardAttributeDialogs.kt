package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.FormatColorReset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner

/**
 * La paleta estándar de Deck (hex sin '#'), la misma que enseña la web para tarjetas y etiquetas.
 */
val cardColorPalette = listOf(
    "31CC7C", // Green
    "317CCC", // Blue
    "FF7A66", // Red/Coral
    "F1DB50", // Yellow
    "7C31CC", // Purple
    "CC317C", // Pink
    "31CCC7", // Cyan
    "CC7C31", // Orange
    "808080", // Gray
    "000000"  // Black
)

/**
 * Los editores de los atributos de una tarjeta, en diálogo.
 *
 * Antes cada uno se desplegaba dentro de su propia sección —«Tap to add:» y una fila de fichas
 * que empujaba la página hacia abajo—, y el color ni eso: sus once círculos estaban SIEMPRE
 * visibles ocupando pantalla para algo que se toca una vez en la vida de la tarjeta. En diálogo,
 * la lista de atributos se lee de un vistazo y el editor sale sólo cuando se pide.
 *
 * Los tres son de selección múltiple salvo el color, así que no llevan «Cancelar»: cada toque se
 * aplica al momento —es lo que ya hacían desplegados— y el botón sólo cierra.
 */
@Composable
fun CardLabelsDialog(
    availableLabels: List<Label>,
    selectedLabels: List<Label>,
    onToggleLabel: (Label) -> Unit,
    onDismiss: () -> Unit,
) {
    AttributePickerDialog(
        title = "Labels",
        emptyText = "This board has no labels yet.",
        isEmpty = availableLabels.isEmpty(),
        testTag = "card_labels_dialog",
        onDismiss = onDismiss,
    ) {
        availableLabels.forEach { label ->
            val labelColor = ColorUtils.parseColorString(label.color)
            PickerRow(
                testTag = "card_picker_label_${label.id}",
                selected = selectedLabels.any { it.id == label.id },
                onClick = { onToggleLabel(label) },
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(labelColor)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = label.title, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun CardAssigneesDialog(
    availableUsers: List<Owner>,
    assignedUsers: List<AssignedUser>,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AttributePickerDialog(
        title = "Assigned to",
        emptyText = "Nobody else has access to this board.",
        isEmpty = availableUsers.isEmpty(),
        testTag = "card_assignees_dialog",
        onDismiss = onDismiss,
    ) {
        availableUsers.forEach { user ->
            val name = user.displayname ?: user.uid
            val isAssigned = assignedUsers.any { it.participant.uid == user.uid }
            PickerRow(
                testTag = "card_picker_user_${user.uid}",
                selected = isAssigned,
                onClick = { if (isAssigned) onUnassignUser(user.uid) else onAssignUser(user) },
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(generateUserColor(user.uid)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = name, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/**
 * El color de la tarjeta. Al ser de valor único, el toque elige **y cierra**: dejarlo abierto
 * obligaría a confirmar algo que ya se ve aplicado detrás.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardColorDialog(
    currentColor: String?,
    onColorSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Color") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .exposeTestTags()
                    .testTag("card_color_dialog")
                    .fillMaxWidth(),
            ) {
                ColorSwatch(
                    testTag = "card_color_swatch_none",
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    isSelected = currentColor.isNullOrBlank(),
                    onClick = {
                        onColorSelected(null)
                        onDismiss()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FormatColorReset,
                        contentDescription = "No color",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                cardColorPalette.forEach { hex ->
                    ColorSwatch(
                        testTag = "card_color_swatch_$hex",
                        color = ColorUtils.parseColorString(hex),
                        isSelected = currentColor?.equals(hex, ignoreCase = true) == true,
                        onClick = {
                            onColorSelected(hex)
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

/** El armazón común de los dos selectores múltiples. */
@Composable
private fun AttributePickerDialog(
    title: String,
    emptyText: String,
    isEmpty: Boolean,
    testTag: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (isEmpty) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier
                        // Un diálogo abre su PROPIA raíz de composición: el `testTagsAsResourceId`
                        // de `MainActivity` no llega aquí y sin esto UiAutomator no ve NINGÚN id
                        // de dentro. Ver `pattern-testtags-no-bajan-a-popups`.
                        .exposeTestTags()
                        .testTag(testTag)
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    content()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

/** Una opción del selector: el contenido a la izquierda y la marca de elegido a la derecha. */
@Composable
private fun PickerRow(
    testTag: String,
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
        Icon(
            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        )
    }
}

@Composable
private fun ColorSwatch(
    testTag: String,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit = {},
) {
    Box(
        modifier = Modifier
            .testTag(testTag)
            .size(44.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = { content() },
    )
}
