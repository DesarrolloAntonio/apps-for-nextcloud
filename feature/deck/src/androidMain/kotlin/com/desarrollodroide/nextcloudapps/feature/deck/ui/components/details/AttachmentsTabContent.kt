package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage as AuthImage
import com.desarrollodroide.nextcloudapps.model.deck.Attachment

@Composable
fun AttachmentsTabContent(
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
    attachments: List<Attachment>,
    isLoading: Boolean,
    /** F45: la carga falló; vacío no significa «no hay». */
    loadFailed: Boolean = false,
    serverUrl: String,
    authHeader: String,
    boardId: Int,
    cardId: Int,
    stackId: Int,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    /**
     * AND-744: pegar una imagen del portapapeles. Null = la plataforma no lo ofrece
     * (iOS por ahora), y entonces el botón ni se pinta.
     */
    onPasteImage: (() -> Unit)? = null,
    /** Hay una imagen esperando en el portapapeles; si no, el botón sale apagado. */
    canPasteImage: Boolean = false,
    isUploading: Boolean = false
) {
    // Una sola lista: la cabecera es el primer elemento y los estados —cargando, vacío— van
    // DENTRO de ella. Antes la cabecera sólo se pintaba en la rama con adjuntos, así que abrir
    // «Files» en una tarjeta sin ninguno dejaba la pantalla sin cabecera, sin pestañas y sin
    // flecha de volver.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            attachments.isEmpty() -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (loadFailed) "Couldn't load attachments. Check your connection and open this tab again." else "No attachments yet",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            AttachmentActions(
                                onAddAttachment = onAddAttachment,
                                onPasteImage = onPasteImage,
                                canPasteImage = canPasteImage,
                                isUploading = isUploading
                            )
                        }
                    }
                }
            }
            else -> {
                items(attachments) { attachment ->
                    AttachmentItem(
                        attachment = attachment,
                        serverUrl = serverUrl,
                        authHeader = authHeader,
                        boardId = boardId,
                        cardId = cardId,
                        stackId = stackId,
                        onDelete = { onDeleteAttachment(attachment.id) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    AttachmentActions(
                        onAddAttachment = onAddAttachment,
                        onPasteImage = onPasteImage,
                        canPasteImage = canPasteImage,
                        isUploading = isUploading
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

/**
 * Los botones de añadir: el fichero de siempre y, si la plataforma lo trae, pegar
 * la imagen que haya en el portapapeles.
 */
@Composable
private fun AttachmentActions(
    onAddAttachment: () -> Unit,
    onPasteImage: (() -> Unit)?,
    canPasteImage: Boolean,
    isUploading: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        OutlinedButton(
            onClick = onAddAttachment,
            enabled = !isUploading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add attachment")
        }
        if (onPasteImage != null) {
            OutlinedButton(
                onClick = onPasteImage,
                // Apagado, no escondido: así se ve que la opción existe aunque ahora
                // mismo no haya nada que pegar.
                enabled = canPasteImage && !isUploading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (canPasteImage) "Paste image" else "No image in clipboard")
            }
        }
    }
}

@Composable
private fun AttachmentItem(
    attachment: Attachment,
    serverUrl: String,
    authHeader: String,
    boardId: Int,
    cardId: Int,
    stackId: Int,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fileName = attachment.extendedData?.info?.basename ?: attachment.data
    val fileSize = attachment.extendedData?.filesize ?: 0L
    // Era el único borrado de la app **sin confirmación**: un tap en una papelera roja pegada al
    // nombre del fichero y el adjunto desaparecía del servidor. Tarjetas, tableros, listas,
    // carpetas, marcadores, notas y feeds preguntan todos.
    var confirmandoBorrado by remember { mutableStateOf(false) }
    val mimeType = attachment.extendedData?.mimetype ?: ""
    val isImage = mimeType.startsWith("image/") && mimeType !in listOf("image/svg+xml", "image/x-icon")

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Image preview or file icon on the left
            if (isImage) {
                val imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl = serverUrl,
                    boardId = boardId,
                    stackId = stackId,
                    cardId = cardId,
                    attachmentId = attachment.id,
                    attachment = attachment,
                    width = 200,
                    height = 200
                )

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    AuthImage(
                        url = imageUrl,
                        contentDescription = fileName,
                        authToken = authHeader,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                        showLoadingIndicator = false,
                        showErrorIcon = true
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = getFileIcon(mimeType),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // File info in the middle
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatFileSize(fileSize),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Delete button on the right
            IconButton(onClick = { confirmandoBorrado = true }) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (confirmandoBorrado) {
        AlertDialog(
            onDismissRequest = { confirmandoBorrado = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete attachment?") },
            text = {
                Text(
                    // Sin medias tintas: el adjunto se va del servidor y no está en ninguna
                    // papelera de la que se pueda sacar.
                    text = "\"$fileName\" will be removed from the card. This can't be undone.",
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmandoBorrado = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmandoBorrado = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun getFileIcon(mimeType: String): ImageVector {
    return when {
        mimeType.startsWith("image/") -> Icons.Outlined.Image
        mimeType == "application/pdf" -> Icons.Outlined.PictureAsPdf
        mimeType.contains("document") || mimeType.contains("text") -> Icons.Outlined.Description
        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "${bytes / (1024 * 1024)} MB"
    }
}
