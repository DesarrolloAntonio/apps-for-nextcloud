package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.mikepenz.markdown.m3.Markdown
import kotlin.math.abs

/** Qué atributo tiene el editor abierto; `null`, ninguno. */
private enum class CardAttribute { Labels, Assignees, DueDate, StartDate, Color }

/** El nombre del color de la paleta de Deck, para no enseñar un hex al usuario. */
private fun cardColorName(hex: String): String = when (hex.uppercase()) {
    "31CC7C" -> "Green"
    "317CCC" -> "Blue"
    "FF7A66" -> "Coral"
    "F1DB50" -> "Yellow"
    "7C31CC" -> "Purple"
    "CC317C" -> "Pink"
    "31CCC7" -> "Cyan"
    "CC7C31" -> "Orange"
    "808080" -> "Gray"
    "000000" -> "Black"
    else -> "Custom"
}

/**
 * Los asignados como valor de una fila: los avatares solapados y los nombres detrás, como el
 * lienzo. Quitar a alguien se hace en el diálogo, así que aquí las fichas no llevan la X.
 */
@Composable
private fun AssigneesValue(assignedUsers: List<AssignedUser>) {
    val names = assignedUsers.map { it.participant.displayname ?: it.participant.uid }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // El solape va en el espaciado y no en un `offset` por avatar: antes el texto compensaba el
        // desplazamiento con un padding de `10 - 8·(n-1)` dp, que con TRES asignados es -6 y Compose
        // lanza «Padding must be non-negative» — la app se cerraba al abrir la tarjeta, y como el
        // destino se restaura, al relanzarla también (autopass 2026-10-07).
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            assignedUsers.take(3).forEachIndexed { index, assigned ->
                val name = names[index]
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(generateUserColor(assigned.participant.uid)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text(
            text = names.joinToString(", "),
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsTabContent(
    /**
     * Lo que va ENCIMA del contenido de la pestaña —cabecera, acción principal y las propias
     * pestañas— pintado DENTRO del scroll de ésta.
     *
     * No es un capricho de estructura: si la cabecera vive fuera, se queda clavada y sólo se
     * desplaza el trozo de abajo, que en un móvil es una ventanita. Metiéndola aquí, la página
     * se desplaza entera y la cabecera se va hacia arriba, como en el lienzo. Cada pestaña tiene
     * su propio scroll, así que cada una tiene que pintarla.
     */
    header: @Composable () -> Unit = {},
    /**
     * El scroll de la pestaña, desde fuera: así cada pestaña conserva su posición al cambiar a otra
     * y volver (antes se creaba aquí y volvía arriba del todo; autopass 2026-10-07).
     */
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    description: String,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (Label) -> Unit,
    onAssignUser: (Owner) -> Unit,
    onUnassignUser: (String) -> Unit,
    onDueDateChange: (String?) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onColorChange: (String?) -> Unit
) {
    var editing by remember { mutableStateOf<CardAttribute?>(null) }
    val selectedLabels = card.labels ?: emptyList()
    val assignedUsers = card.assignedUsers ?: emptyList()
    val isArchived = card.archived

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        header()

        // El contenido de la pestaña sí va con margen; la cabecera NO, que va a sangre
        // —el color de la cabecera llega a los bordes de la pantalla, como en el lienzo—.
        Column(modifier = Modifier.padding(16.dp)) {
            // TODOS los atributos en UN panel, como el lienzo. Eran cuatro tarjetas —etiquetas,
            // asignados, fechas, color—, cada una con su cabecera en negrita, sus 16dp de relleno
            // y otros 16 de separación con la siguiente: media pantalla para decir que la tarjeta
            // no tiene ni fecha ni color. Y el color enseñaba SIEMPRE sus once círculos.
            //
            // Además, **lo que está vacío no ocupa una fila**: baja al montón de chips del final.
            // Una tarjeta recién creada tenía cuatro filas seguidas diciendo «Nobody», «No due
            // date», «No start date» y «None» —cuatro iconos, cuatro títulos y ni un dato—; ahora
            // es una línea de chips con los que ponérselos.
            val due = card.duedate?.takeIf { it.isNotBlank() }
            val start = card.startdate?.takeIf { it.isNotBlank() }
            val colorHex = card.color?.takeIf { it.isNotBlank() }
            val editable = !isArchived

            // Las etiquetas se ven en la cabecera, así que aquí NO llevan fila: sólo el chip que
            // abre su diálogo. Repetirlas en el panel era enseñar dos veces lo mismo.
            val chips = buildList<Pair<String, CardAttribute>> {
                if (editable) add("Add labels" to CardAttribute.Labels)
                if (editable && assignedUsers.isEmpty()) add("Add assignee" to CardAttribute.Assignees)
                if (editable && due == null) add("Add due date" to CardAttribute.DueDate)
                if (editable && start == null) add("Add start date" to CardAttribute.StartDate)
                if (editable && colorHex == null) add("Add color" to CardAttribute.Color)
            }
            val hasRows = assignedUsers.isNotEmpty() || due != null || start != null || colorHex != null

            if (hasRows || chips.isNotEmpty()) {
                CardAttributesPanel {
                    if (assignedUsers.isNotEmpty()) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Group,
                            label = "Assigned to",
                            testTag = "card_attr_assignees",
                            restShape = ExpressiveShape.Cookie,
                            pressShape = ExpressiveShape.Clover,
                            onEdit = if (editable) ({ editing = CardAttribute.Assignees }) else null,
                        ) {
                            AssigneesValue(assignedUsers)
                        }
                    }

                    if (due != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Event,
                            label = "Due",
                            testTag = "card_attr_due",
                            restShape = ExpressiveShape.Clover,
                            pressShape = ExpressiveShape.Squircle,
                            onEdit = if (editable) ({ editing = CardAttribute.DueDate }) else null,
                        ) {
                            CardDateValue(due)
                        }
                    }

                    if (start != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Schedule,
                            label = "Start",
                            testTag = "card_attr_start",
                            restShape = ExpressiveShape.Sunny,
                            pressShape = ExpressiveShape.Cookie,
                            onEdit = if (editable) ({ editing = CardAttribute.StartDate }) else null,
                        ) {
                            CardDateValue(start)
                        }
                    }

                    if (colorHex != null) {
                        CardAttributeRow(
                            icon = Icons.Outlined.Palette,
                            label = "Color",
                            testTag = "card_attr_color",
                            restShape = ExpressiveShape.Burst,
                            pressShape = ExpressiveShape.Clover,
                            onEdit = if (editable) ({ editing = CardAttribute.Color }) else null,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(ColorUtils.parseColorString(colorHex))
                                )
                                Text(
                                    text = cardColorName(colorHex),
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    if (chips.isNotEmpty()) {
                        // Con su título: los botones colgando debajo de las filas no decían de qué
                        // iban. «ADD TO CARD» los presenta como lo que la tarjeta aún NO tiene.
                        CardAttributeActionsLabel(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = if (hasRows) 6.dp else 14.dp,
                            )
                        )
                        FlowRow(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = 8.dp,
                                bottom = 14.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            chips.forEach { (label, attribute) ->
                                CardAttributeChip(
                                    label = label,
                                    testTag = "card_attr_add_${attribute.name.lowercase()}",
                                    onClick = { editing = attribute },
                                )
                            }
                        }
                    }
                }
            }

            when (editing) {
                CardAttribute.Labels -> CardLabelsDialog(
                    availableLabels = availableLabels,
                    selectedLabels = selectedLabels,
                    onToggleLabel = onToggleLabel,
                    onDismiss = { editing = null },
                )
                CardAttribute.Assignees -> CardAssigneesDialog(
                    availableUsers = availableUsers,
                    assignedUsers = assignedUsers,
                    onAssignUser = onAssignUser,
                    onUnassignUser = onUnassignUser,
                    onDismiss = { editing = null },
                )
                CardAttribute.DueDate -> CardDateTimePickerDialog(
                    value = card.duedate,
                    onValueChange = onDueDateChange,
                    onDismiss = { editing = null },
                )
                CardAttribute.StartDate -> CardDateTimePickerDialog(
                    value = card.startdate,
                    onValueChange = onStartDateChange,
                    onDismiss = { editing = null },
                )
                CardAttribute.Color -> CardColorDialog(
                    currentColor = card.color,
                    onColorSelected = onColorChange,
                    onDismiss = { editing = null },
                )
                null -> Unit
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Archived card notice
            if (isArchived) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "This card is archived",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    }
                }

                // Unarchive card button
                OutlinedButton(
                    onClick = onUnarchiveCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Unarchive,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unarchive card")
                }
            }

            // Description section
            DescriptionSection(
                description = description,
                onDescriptionChange = onDescriptionChange,
                isArchived = isArchived
            )
        }
    }
}

@Composable
private fun DescriptionSection(
    description: String,
    onDescriptionChange: (String) -> Unit,
    isArchived: Boolean
) {
    // QA-A5-14: con `remember` a secas, girar el móvil se llevaba por delante la descripción a
    // medio escribir —la Activity se recrea, el manifest no declara `configChanges`— y el guard del
    // atrás no cubre la rotación: no había aviso ni forma de recuperarla. `rememberSaveable` la
    // guarda en el `Bundle`, que es lo que sobrevive a la recreación.
    var isEditing by rememberSaveable { mutableStateOf(false) }
    // Local state for editing - only sync to server when user saves
    var editingDescription by rememberSaveable(description) { mutableStateOf(description) }

    // Avisar antes de tirar la descripción.
    //
    // Se editaba en un buffer local y tanto la X como el botón atrás lo descartaban en silencio:
    // escribías medio párrafo, salías sin darte cuenta, y no había ni aviso ni forma de recuperarlo.
    // Aquí NO se autoguarda como en Notes a propósito: la descripción de una card es un campo con
    // botón de guardar explícito, y guardar a escondidas sería igual de sorprendente que perderlo.
    val hasUnsavedDescription = isEditing && editingDescription != description
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    // El atrás no saca de la pantalla mientras haya texto sin guardar: pregunta primero.
    InterceptBackWhile(enabled = hasUnsavedDescription) { showDiscardDialog = true }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("The description has changes that haven't been saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingDescription = description
                        isEditing = false
                        showDiscardDialog = false
                    }
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") }
            }
        )
    }

    // La cabecera va DENTRO del panel, como en el lienzo. Fuera obligaba a separar el título
    // del bloque que titula, y sumaba otro hueco a una página que ya iba sobrada de ellos.
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Description",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                if (!isArchived) {
                    Row {
                        if (isEditing) {
                            // Cancel button
                            IconButton(
                                onClick = {
                                    if (hasUnsavedDescription) {
                                        showDiscardDialog = true
                                    } else {
                                        editingDescription = description
                                        isEditing = false
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Cancel",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (isEditing) {
                                    // Save the description
                                    if (editingDescription != description) {
                                        onDescriptionChange(editingDescription)
                                    }
                                    isEditing = false
                                } else {
                                    isEditing = true
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isEditing) Icons.Outlined.Check else Icons.Outlined.Edit,
                                contentDescription = if (isEditing) "Save" else "Edit",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (isEditing && !isArchived) {
                // Markdown toolbar
                MarkdownToolbar(
                    onInsertMarkdown = { markdown ->
                        editingDescription = editingDescription + markdown
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // F8 (QA 2026-11-13): pulsar «Edit» abría el campo sin foco ni teclado: había que
                // tocarlo otra vez, y lo que se escribía antes de ese toque no iba a ninguna parte.
                val focoDescripcion = remember { FocusRequester() }
                LaunchedEffect(Unit) { focoDescripcion.requestFocus() }

                // Edit mode - simple TextField without border
                BasicTextField(
                    value = editingDescription,
                    onValueChange = { editingDescription = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focoDescripcion)
                        // Tag y nombre propios: el texto de ayuda del `decorationBox` no llega al
                        // árbol de accesibilidad, y un test que caía en «el primer EditText»
                        // escribía la descripción en el TÍTULO (quedaban tarjetas
                        // «DETAIL_…E2Edesc…» en `card_tests`; autopass 2026-10-07).
                        .testTag("card_description_input")
                        .semantics { contentDescription = "Description" }
                        .heightIn(min = 150.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    ),
                    decorationBox = { innerTextField ->
                        Box {
                            if (editingDescription.isEmpty()) {
                                Text(
                                    text = "Add a description (supports Markdown)...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    fontSize = 14.sp
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            } else {
                // View mode - rendered Markdown, con las casillas de tarea clicables.
                if (description.isNotEmpty()) {
                    TaskListMarkdown(
                        content = description,
                        modifier = Modifier.fillMaxWidth(),
                        // Marcar una casilla guarda al momento: es un gesto de un toque, no una
                        // edición de texto, así que pedir "guardar" después sería absurdo.
                        // En archivada se pasa null y quedan como estaban: sólo lectura.
                        onToggleTask = if (isArchived) null else onDescriptionChange
                    )
                } else {
                    Text(
                        text = if (isArchived) "No description" else "Tap edit to add a description...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownToolbar(
    onInsertMarkdown: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Bold
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatBold,
            contentDescription = "Bold",
            onClick = { onInsertMarkdown("**text**") }
        )

        // Italic
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = "Italic",
            onClick = { onInsertMarkdown("*text*") }
        )

        // Strikethrough
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = "Strikethrough",
            onClick = { onInsertMarkdown("~~text~~") }
        )

        // Heading
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = "Heading",
            onClick = { onInsertMarkdown("\n# Heading\n") }
        )

        // Bullet list
        MarkdownToolbarButton(
            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
            contentDescription = "Bullet list",
            onClick = { onInsertMarkdown("\n- Item\n") }
        )

        // Numbered list
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = "Numbered list",
            onClick = { onInsertMarkdown("\n1. Item\n") }
        )

        // Code
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = "Code",
            onClick = { onInsertMarkdown("`code`") }
        )

        // Link
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = "Link",
            onClick = { onInsertMarkdown("[text](url)") }
        )
    }
}

@Composable
private fun MarkdownToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal fun generateUserColor(username: String): Color {
    val colors = listOf(
        Color(0xFFE91E63), // Pink
        Color(0xFF9C27B0), // Purple
        Color(0xFF673AB7), // Deep Purple
        Color(0xFF3F51B5), // Indigo
        Color(0xFF2196F3), // Blue
        Color(0xFF00BCD4), // Cyan
        Color(0xFF009688), // Teal
        Color(0xFF4CAF50), // Green
        Color(0xFF8BC34A), // Light Green
        Color(0xFFFF9800), // Orange
        Color(0xFFFF5722), // Deep Orange
        Color(0xFF795548), // Brown
        Color(0xFF607D8B)  // Blue Grey
    )

    val hash = username.hashCode()
    val index = abs(hash) % colors.size
    return colors[index]
}
