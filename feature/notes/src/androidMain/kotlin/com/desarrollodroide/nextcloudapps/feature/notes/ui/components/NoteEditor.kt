package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.mikepenz.markdown.m3.Markdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.mikepenz.markdown.m3.markdownTypography
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditor(
    title: String,
    content: String,
    category: String,
    /**
     * Cuándo se tocó por última vez, en segundos Unix. `0` en una nota nueva, que aún no se ha
     * modificado nunca — entonces no se pinta nada.
     */
    modified: Long = 0,
    isFavorite: Boolean = false,
    isNewNote: Boolean = false,
    /**
     * La nota está compartida contigo **sin permiso de escritura**. No se ofrece editarla: el
     * servidor rechaza el `PUT` y antes eso acababa en un conflicto fantasma (QA-A2-04).
     */
    readOnly: Boolean = false,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCategoryClick: () -> Unit,
    onSave: () -> Unit,
    /**
     * Salir del editor. **Guarda**, no descarta.
     *
     * Antes esto se llamaba `onCancel` y la flecha de atrás llamaba a `cancelEditing()`. Con el
     * autoguardado de 2 s eso no era "cancelar" sino un borrado parcial: lo tecleado en los últimos
     * dos segundos se iba, y una nota NUEVA escrita en menos de dos segundos **desaparecía entera**,
     * sin aviso (medido en tablet el 2026-09-02: la nota no existía ni en Room ni en el servidor).
     * Encima era incoherente con el propio Android — el gesto de atrás del sistema lo captura el
     * scaffold y NO pasaba por aquí, así que el gesto conservaba y la flecha borraba.
     *
     * iOS ya salía guardando desde IOS-33. Ahora las dos plataformas hacen lo mismo, que es además
     * lo que hacen Apple Notes y la web de Nextcloud: no hay "cancelar", hay deshacer.
     */
    onClose: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    /** Hide the back arrow when the editor is a permanently-visible pane
     *  (tablet 3-pane), where there is nothing to navigate back from. */
    showBackButton: Boolean = true
) {
    // Una nota EXISTENTE se abre para leerla, no para ver su código fuente: es lo que hacen iOS
    // (`NoteEditorView.viewerContent`) y la web. Una nota nueva se abre en edición, obviamente.
    //
    // `remember { isNewNote }` congela el valor de la PRIMERA composición a propósito: `isNewNote`
    // se vuelve false en cuanto el autoguardado crea la nota, y sin congelarlo el editor saltaría
    // a modo lectura a mitad de escribir.
    val startedAsNewNote = remember { isNewNote }
    var isPreviewMode by remember { mutableStateOf(!startedAsNewNote) }
    if (readOnly && !isPreviewMode) isPreviewMode = true

    // El cuerpo se edita como `TextFieldValue` y no como `String` porque la barra de markdown
    // necesita saber **dónde está el cursor**: antes hacía `onContentChange(content + markdown)`, o
    // sea que editando a mitad de una nota y pulsando «negrita» los `**text**` se iban al final del
    // documento. iOS ya lo hacía bien (por eso su `MarkdownTextView` es un `UITextView`).
    var contentField by remember { mutableStateOf(TextFieldValue(content)) }
    var escribiendo by remember { mutableStateOf(false) }
    // Realineado cuando el texto cambia desde FUERA (cambiar de nota, restaurar tras matar el
    // proceso, resolver un conflicto) **y sólo mientras nadie está escribiendo**.
    //
    // QA-A2-02: el estado del ViewModel llega con retraso —una actualización asíncrona por tecla—,
    // así que en una ráfaga este efecto se disparaba con un valor VIEJO y reponía el campo con él:
    // se perdían y se desordenaban caracteres. Medido en el emulador: «RAPIDO0123456789» acababa
    // en «RAPDO034679…1I». Con el foco puesto manda el campo, que es lo que dice la guía de Compose
    // para estado hospedado de forma asíncrona; sin foco manda quien traiga el texto de fuera.
    LaunchedEffect(content, escribiendo) {
        if (!escribiendo && content != contentField.text) {
            val caret = contentField.selection.start.coerceIn(0, content.length)
            contentField = TextFieldValue(content, TextRange(caret))
        }
    }
    fun setContent(nuevo: TextFieldValue) {
        val cambioElTexto = nuevo.text != contentField.text
        contentField = nuevo
        if (cambioElTexto) onContentChange(nuevo.text)
    }

    // El "+" que crea la nota está en OTRO panel. En la tablet el cambio ocurre lejos de donde has
    // pulsado, y "Edit Note" → "New Note" son dos textos casi idénticos: pasa desapercibido. Dos
    // avisos, y a propósito no sólo de color (WCAG 1.4.1: el color no puede ser el único canal).
    val titleFocusRequester = remember { FocusRequester() }
    // El cursor en el Título: movimiento, y justo donde vas a escribir.
    // Se probó además un tinte de acento en el rótulo "New Note" y **no se apreciaba**: el color
    // necesita SUPERFICIE, y ahí son ~150 px de texto vistos de reojo. Sustituido por la entrada
    // animada de abajo — la visión periférica detecta movimiento, no matices de color.
    val enter = remember { Animatable(1f) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(isNewNote) {
        if (isNewNote) {
            // Un solo `requestFocus()` NO basta en el teléfono: el panel del editor entra animado y
            // en el primer fotograma el campo todavía no está adjunto, así que la petición lanza,
            // el `runCatching` se la tragaba y te quedabas con una nota nueva sin cursor ni teclado
            // (medido: `dumpsys input_method` → `mInputShown=false`). En la tablet colaba de milagro
            // porque los dos paneles ya están compuestos. Se reintenta hasta que agarra.
            var gotFocus = false
            repeat(20) {
                if (!gotFocus) {
                    gotFocus = runCatching { titleFocusRequester.requestFocus() }.isSuccess
                    if (!gotFocus) delay(25)
                }
            }
            if (gotFocus) keyboard?.show()
            enter.snapTo(0f)
            enter.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            // Esta rama NO es decorativa: sin ella el editor se queda EN BLANCO.
            // `isNewNote` puede pasar a false a mitad de la animación (cambias de categoría en la
            // tablet: `selectCategory` deja `selectedNote = null` un instante —isNewNote true, la
            // animación arranca en alpha 0— y acto seguido AND-752 selecciona la primera nota).
            // Al cambiar la key, la corrutina se CANCELA donde esté, y `enter` se queda congelado
            // cerca de 0: el panel entero, que va con `alpha = enter.value`, es invisible aunque
            // sus botones respondan. Reponer el alpha al salir del modo "nota nueva".
            enter.snapTo(1f)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        // AND-753: "Edit Note" era un rótulo de MODO, no de contenido, y encima
                        // mentía por omisión: toda nota abierta es editable, así que no distinguía
                        // nada. El título de la nota está justo debajo en un TextField enorme, y la
                        // categoría, en su chip — repetir cualquiera de los dos aquí sobra.
                        // Se deja vacío para una nota existente (como Keep o Apple Notes), y así
                        // "New Note" pasa de ser una de dos etiquetas casi iguales a la ÚNICA que
                        // aparece: es lo que hace que se note que acabas de crear algo.
                        if (isNewNote) Text("New Note")
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    navigationIcon = {
                        if (showBackButton) {
                            FilledIconButton(
                                onClick = onClose,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    // Era "Cancel", y encima mentía: con el autoguardado no
                                    // cancelaba nada, sólo tiraba los últimos 2 s.
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        if (readOnly) {
                            // En vez del lápiz, decir por qué no lo hay.
                            AssistChip(
                                onClick = { },
                                enabled = false,
                                label = { Text("Read-only") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        } else {
                            FilledIconButton(
                                onClick = { isPreviewMode = !isPreviewMode },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isPreviewMode) Icons.Default.Edit
                                    else Icons.Default.Visibility,
                                    contentDescription = if (isPreviewMode) "Edit" else "Preview"
                                )
                            }
                        }
                        if (onToggleFavorite != null) {
                            FilledIconButton(
                                onClick = onToggleFavorite,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isFavorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Star
                                    else Icons.Outlined.StarBorder,
                                    contentDescription = if (isFavorite) "Remove from favorites"
                                    else "Add to favorites"
                                )
                            }
                        }
                        // Sin permiso de escritura tampoco se puede borrar: el servidor responde
                        // 403 y la nota se quedaría en `PENDING_DELETE` escondida para siempre.
                        if (onDelete != null && !readOnly) {
                            FilledIconButton(
                                onClick = onDelete,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete note"
                                )
                            }
                        }
                        // F21 (QA 2026-11-13): en lectura el ✓ no tenía nada que guardar; atrás ya
                        // guarda y cierra. Sólo se enseña editando.
                        if (!readOnly && !isPreviewMode) FilledIconButton(
                            onClick = onSave,
                            // Nextcloud Notes deriva el título de la primera línea, así que exigir
                            // título aparte bloquearía guardar una nota con sólo cuerpo. Sólo se
                            // bloquea cuando no hay NADA que guardar, que es además lo que el
                            // servidor rechaza ("Note must have a title or content"). Paridad con
                            // iOS, que ya lo deshabilitaba (NoteEditorView).
                            enabled = title.isNotBlank() || content.isNotBlank(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save note"
                            )
                        }
                    }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .graphicsLayer {
                    // Entrada del contenido al crear una nota. El "+" vive en OTRO panel, así que
                    // sin esto el cambio ocurre fuera de donde estás mirando y no te enteras.
                    // Respeta el ANIMATOR_DURATION_SCALE del sistema: con animaciones desactivadas
                    // es instantáneo y queda el cursor como único aviso, que es lo correcto.
                    alpha = enter.value
                    translationY = (1f - enter.value) * 24.dp.toPx()
                }
        ) {
            // AND-749 ("también se abre el teclado al entrar al detalle"): el campo Título es el
            // primer enfocable del pane, así que la captura automática lo elegía y abría el
            // teclado sólo por abrir una nota. El sink se lo lleva.
            //
            // Pero SÓLO al abrir una nota existente. En una nota nueva el teclado es justo lo que
            // se quiere, y el sink se comía el foco que pedía `titleFocusRequester`: en el teléfono
            // creabas una nota y te quedabas sin cursor y sin teclado (`mInputShown=false`, medido
            // el 2026-09-02). El comentario viejo decía que "no estorba a la nota nueva"; estorbaba.
            if (!startedAsNewNote) FocusSink()
            // En LECTURA el título se pinta como un título, no como un campo de formulario con
            // su recuadro: ese recuadro era el resto de cuando el editor no tenía modo lectura.
            if (isPreviewMode) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                )
                // La fecha estaba en la lista y se perdía justo al abrir la nota, que es cuando
                // uno se pregunta si lo que lee es de esta semana o de hace un año. Va aquí, como
                // en el lienzo (*11 — Note*).
                val cuando = formatRelativeTime(modified)
                if (cuando.isNotBlank()) {
                    Text(
                        text = "Modified $cuando",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    )
                }
            } else {
            // Title field
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                placeholder = {
                    Text(
                        "Title",
                        style = TextStyle(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                },
                textStyle = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .focusRequester(titleFocusRequester),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                    // Con el color de Material, «Title» en negrita parecía un título ya escrito
                    // (prueba interna de Play, 2026-11-11). El mismo tono que el login.
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                ),
                singleLine = true
            )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category chip
            SuggestionChip(
                onClick = onCategoryClick,
                label = {
                    Text(
                        text = category.ifBlank { "No category" },
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (isPreviewMode) {
                // Preview mode - rendered Markdown.
                // SelectionContainer: en Compose un `Text` no se puede seleccionar si no lo
                // envuelve uno. Sin esto, la nota en modo lectura no se podía ni copiar.
                SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    if (content.isNotEmpty()) {
                        // F15 (QA 2026-11-13): las casillas `- [ ]` eran dibujo; la web de Notes las
                        // marca con un toque. Marcar edita el contenido y el autoguardado lo sube.
                        val tipografia = noteMarkdownTypography()
                        TaskListMarkdown(
                            content = content,
                            modifier = Modifier.fillMaxWidth(),
                            onToggleTask = if (readOnly) null else onContentChange,
                            renderMarkdown = { c, m -> Markdown(content = c, typography = tipografia, modifier = m) }
                        )
                    } else {
                        Text(
                            // F21 (QA 2026-11-13): «Nothing to preview» sonaba a modo de vista previa
                            // roto; lo que pasa es que la nota está vacía.
                            text = "This note is empty",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
                }
            } else {
                // Edit mode - Markdown toolbar + text editor
                MarkdownToolbar(
                    onAction = { action -> setContent(applyMarkdown(contentField, action)) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Content editor
                OutlinedTextField(
                    value = contentField,
                    onValueChange = { setContent(it) },
                    placeholder = {
                        Text("Write your note (supports Markdown)...")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        // Con el foco puesto manda el campo: ver el comentario de `escribiendo`.
                        .onFocusChanged { escribiendo = it.isFocused },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    ),
                    maxLines = Int.MAX_VALUE
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    } // Surface
}

/**
 * Lo que hace cada botón de la barra de markdown.
 *
 * Se modela como dato en vez de como un `String` a concatenar porque la inserción depende del
 * cursor y de la selección: no es lo mismo envolver («negrita» sobre texto seleccionado) que
 * marcar la línea entera («lista», «cita», «tarea»).
 */
internal sealed interface MarkdownAction {
    /** Envuelve la selección, o inserta [placeholder] ya seleccionado si no hay nada elegido. */
    data class Wrap(val prefix: String, val suffix: String, val placeholder: String) : MarkdownAction

    /** Antepone [prefix] a la línea donde está el cursor (encabezado, lista, cita, tarea). */
    data class LinePrefix(val prefix: String) : MarkdownAction
}

/**
 * Aplica una acción de la barra **en el cursor**.
 *
 * Antes esto era `onContentChange(content + markdown)`: editando a mitad de una nota, pulsar
 * «negrita» escribía `**text**` al FINAL del documento. Ahora envuelve lo seleccionado —y si no hay
 * selección, deja el texto de relleno seleccionado para que lo sustituyas escribiendo, igual que
 * hace el `MarkdownTextView` de iOS.
 */
internal fun applyMarkdown(valor: TextFieldValue, action: MarkdownAction): TextFieldValue {
    val texto = valor.text
    return when (action) {
        is MarkdownAction.Wrap -> {
            val ini = valor.selection.min
            val fin = valor.selection.max
            val seleccionado = texto.substring(ini, fin)
            val cuerpo = seleccionado.ifEmpty { action.placeholder }
            val nuevo = texto.substring(0, ini) + action.prefix + cuerpo + action.suffix +
                texto.substring(fin)
            val inicioCuerpo = ini + action.prefix.length
            TextFieldValue(nuevo, TextRange(inicioCuerpo, inicioCuerpo + cuerpo.length))
        }
        is MarkdownAction.LinePrefix -> {
            val cursor = valor.selection.min
            // Principio de la línea del cursor. `lastIndexOf` mira hacia atrás desde `cursor - 1`
            // para que estando ya al principio de una línea no salte a la anterior.
            val inicioLinea = if (cursor == 0) 0 else texto.lastIndexOf('\n', cursor - 1) + 1
            val nuevo = texto.substring(0, inicioLinea) + action.prefix + texto.substring(inicioLinea)
            TextFieldValue(nuevo, TextRange(cursor + action.prefix.length))
        }
    }
}

@Composable
private fun MarkdownToolbar(
    onAction: (MarkdownAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatBold,
            contentDescription = "Bold",
            onClick = { onAction(MarkdownAction.Wrap("**", "**", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = "Italic",
            onClick = { onAction(MarkdownAction.Wrap("*", "*", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = "Strikethrough",
            onClick = { onAction(MarkdownAction.Wrap("~~", "~~", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = "Heading",
            onClick = { onAction(MarkdownAction.LinePrefix("# ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
            contentDescription = "Bullet list",
            onClick = { onAction(MarkdownAction.LinePrefix("- ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = "Numbered list",
            onClick = { onAction(MarkdownAction.LinePrefix("1. ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = "Code",
            onClick = { onAction(MarkdownAction.Wrap("`", "`", "code")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = "Link",
            onClick = { onAction(MarkdownAction.Wrap("[", "](url)", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.CheckBox,
            contentDescription = "Checkbox",
            onClick = { onAction(MarkdownAction.LinePrefix("- [ ] ")) }
        )
    }
}

@Composable
private fun MarkdownToolbarButton(
    icon: ImageVector,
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

@Preview
@Composable
fun NoteEditorNewEmptyPreview() {
    MaterialTheme {
        // El ✓ tiene que salir APAGADO: sin título ni cuerpo no hay nada que guardar, y el
        // servidor rechaza la nota ("Note must have a title or content").
        NoteEditor(
            title = "",
            content = "",
            category = "",
            isNewNote = true,
            onTitleChange = {},
            onContentChange = {},
            onCategoryClick = {},
            onSave = {},
            onClose = {}
        )
    }
}

@Preview
@Composable
fun NoteEditorExistingPreview() {
    MaterialTheme {
        NoteEditor(
            title = "Reunión del lunes",
            content = "# Puntos\n\n- Repasar el backlog\n- Cerrar QA-20\n",
            category = "Trabajo",
            isFavorite = true,
            isNewNote = false,
            onTitleChange = {},
            onContentChange = {},
            onCategoryClick = {},
            onSave = {},
            onClose = {},
            onToggleFavorite = {},
            onDelete = {}
        )
    }
}

/**
 * Tamaños de los encabezados de una nota en modo lectura.
 *
 * La librería pone por defecto `h1`–`h3` en los estilos *display* de Material (57, 45 y 36 sp):
 * pensados para titulares de pantalla, no para el texto de una nota, donde un `# Título` se comía
 * media pantalla del móvil (visto al hacer las capturas de Play, 2026-10-22). Aquí van de 24 a 16 sp,
 * como mucho un poco más grandes que el cuerpo (16 sp), en negrita para que se sigan distinguiendo.
 */
@Composable
private fun noteMarkdownTypography() = with(MaterialTheme.typography) {
    markdownTypography(
        h1 = headlineSmall.copy(fontWeight = FontWeight.Bold),
        h2 = titleLarge.copy(fontWeight = FontWeight.Bold),
        h3 = titleLarge.copy(fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        h4 = titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        h5 = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        h6 = titleMedium.copy(fontWeight = FontWeight.Medium)
    )
}
