package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils as DeckDateUtils
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.deck.Comment

@Composable
fun CommentsTabContent(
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
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    comments: List<Comment>,
    isLoading: Boolean,
    /** F45: la carga falló; vacío no significa «no hay». */
    loadFailed: Boolean = false,
    /** Quién soy, para saber qué burbujas van a la derecha. Sin él, todas van a la izquierda. */
    currentUserId: String? = null,
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit
) {
    var commentText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<Comment?>(null) }
    var commentToDelete by remember { mutableStateOf<Comment?>(null) }

    // Delete confirmation dialog
    commentToDelete?.let { comment ->
        AlertDialog(
            onDismissRequest = { commentToDelete = null },
            title = { Text("Delete comment") },
            text = { Text("Are you sure you want to delete this comment?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteComment(comment.id)
                        commentToDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { commentToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Una sola lista: la cabecera es el primer elemento, y la caja de escribir y los estados
    // —cargando, sin comentarios— van dentro de ella. Antes la cabecera sólo se pintaba en la
    // rama con comentarios: una tarjeta sin ninguno se quedaba sin cabecera ni pestañas.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { header() }

        when {
            isLoading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            comments.isEmpty() -> item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Comment,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (loadFailed) "Couldn't load comments. Check your connection and open this tab again." else "No comments yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
            else -> items(comments) { comment ->
                CommentItem(
                    comment = comment,
                    isMine = currentUserId != null && comment.actorId == currentUserId,
                    onReply = { replyingTo = comment },
                    onDelete = { commentToDelete = comment },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // La caja de escribir va al FINAL, debajo de la conversación, como en el lienzo y como en
        // cualquier chat: arriba separaba la cabecera de los comentarios y obligaba a leer al revés.
        item {
            // Sin el avatar del propio usuario: en un compositor de una línea ocupaba sitio para
            // recordarte quién eres, que es lo único que ya sabes.
            Column(modifier = Modifier.padding(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Reply indicator
                        replyingTo?.let { reply ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reply.actorDisplayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = reply.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { replyingTo = null },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Cancel reply",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // La caja, como la píldora del lienzo: 56dp de alto, esquina completa y
                        // el botón de enviar RELLENO al final. Era un `OutlinedTextField` metido
                        // en un `Surface` de esquina 8 con el avatar al lado — tres cajas para un
                        // campo de una línea, y el enviar como un icono suelto que no parecía un
                        // botón.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (commentText.isEmpty()) {
                                    Text(
                                        text = if (replyingTo != null) {
                                            "Write a reply..."
                                        } else {
                                            "Write a comment..."
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = commentText,
                                    onValueChange = { commentText = it },
                                    // Con tag propio: en esta pantalla hay DOS campos de texto —el
                                    // título de la tarjeta en la cabecera es otro— y un test que
                                    // busca «el primer EditText» acaba escribiendo el comentario
                                    // en el título. Pasó: quedaron tarjetas llamadas
                                    // «E2E test comment 1788884070694».
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("card_comment_input")
                                        // El campo no tenía nombre para accesibilidad (UiAutomator
                                        // lo marca NAF y TalkBack dice sólo «cuadro de edición»):
                                        // el texto de ayuda de al lado no llegaba al árbol
                                        // (autopass 2026-10-07).
                                        .semantics {
                                            contentDescription = if (replyingTo != null) {
                                                "Write a reply"
                                            } else {
                                                "Write a comment"
                                            }
                                        },
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    maxLines = 4
                                )
                            }

                            val puedeEnviar = commentText.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(44.dp)
                                    .clip(ExpressiveShape.Squircle.asShape())
                                    .background(
                                        if (puedeEnviar) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        }
                                    )
                                    .clickable(enabled = puedeEnviar) {
                                        onAddComment(commentText, replyingTo?.id)
                                        commentText = ""
                                        replyingTo = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Send",
                                    modifier = Modifier.size(20.dp),
                                    tint = if (puedeEnviar) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                            }
                        }
                    }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Un comentario, como **burbuja de conversación** (*04 — Card* del lienzo).
 *
 * Era una fila plana: avatar, nombre, hora y el texto debajo, todas iguales y todas a la
 * izquierda. En una tarjeta compartida eso es una lista de actas, no una conversación — no se ve
 * de un vistazo quién dijo qué ni cuál es tuyo. Los míos van a la derecha y en
 * `primaryContainer`; los demás a la izquierda. La esquina que apunta al avatar se queda pequeña,
 * que es lo que hace que la burbuja «salga» de quien habla.
 */
@Composable
private fun CommentItem(
    comment: Comment,
    isMine: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val esquina = 28.dp
    val pico = 8.dp
    val forma = if (isMine) {
        RoundedCornerShape(esquina, pico, esquina, esquina)
    } else {
        RoundedCornerShape(pico, esquina, esquina, esquina)
    }
    val fondo = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contenido = if (isMine) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        if (!isMine) CommentAvatar(comment)

        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .weight(1f, fill = false)
                .clip(forma)
                .background(fondo)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.actorDisplayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contenido,
                )
                Text(
                    text = formatRelativeTime(comment.creationDateTime),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = contenido.copy(alpha = 0.65f),
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onReply, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                        contentDescription = "Reply",
                        modifier = Modifier.size(17.dp),
                        tint = contenido.copy(alpha = 0.7f),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete",
                        modifier = Modifier.size(17.dp),
                        tint = contenido.copy(alpha = 0.7f),
                    )
                }
            }

            comment.replyTo?.let { parentComment ->
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(contenido.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(contenido.copy(alpha = 0.5f))
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = parentComment.actorDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = contenido.copy(alpha = 0.8f),
                        )
                        Text(
                            text = parentComment.message,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = contenido.copy(alpha = 0.7f),
                        )
                    }
                }
            }

            Text(
                text = comment.message,
                modifier = Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = contenido,
            )
        }

        if (isMine) CommentAvatar(comment)
    }
}

/** La inicial de quien habla, en la forma de galleta del lienzo. */
@Composable
private fun CommentAvatar(comment: Comment) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(ExpressiveShape.Cookie.asShape())
            .background(getAvatarColor(comment.actorId)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = getInitials(comment.actorDisplayName),
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun getInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "${parts[0].take(1)}${parts.last().take(1)}".uppercase()
    }
}

/**
 * F25 (QA 2026-11-13): aquí había una paleta propia de 8 colores con `hashCode()`, así que la misma
 * persona salía de un color en los comentarios y de otro en sus tarjetas y en el filtro. Ahora es
 * `userColorHex` (`core/model`), el que usan el resto de pantallas y también iOS.
 */
private fun getAvatarColor(actorId: String): Color =
    Color(("FF" + userColorHex(actorId)).toLong(16))

/**
 * La hora del comentario, en la zona del dispositivo.
 *
 * Antes esto partía la cadena por la `T` y se quedaba con la hora tal cual, **tirando el desfase**:
 * el servidor manda UTC, así que un comentario escrito a las 07:48 en Madrid salía como 05:48 —dos
 * horas en el pasado, y justo debajo de un «Modified 07:47» que sí era local—.
 */
/**
 * «hace 2 h», no «2026-09-09 09:04».
 *
 * Se llamaba `formatRelativeTime` y devolvía la fecha absoluta, que es lo contrario de lo que
 * promete el nombre. En una conversación la hora exacta no dice nada; lo que se quiere saber es
 * si es de hace un rato o de la semana pasada.
 */
private fun formatRelativeTime(isoDateTime: String): String =
    DeckDateUtils.formatRelativeTime(isoDateTime)
