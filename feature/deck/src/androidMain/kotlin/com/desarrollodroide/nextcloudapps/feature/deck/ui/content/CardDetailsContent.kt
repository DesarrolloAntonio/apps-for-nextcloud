package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.ActivityTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardLinkPreview
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.AttachmentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CommentsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.DetailsTabContent
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner

/**
 * Reusable content for displaying card details with tabs.
 * This composable contains the tabs (Details, Attachments, Comments, Activity) and their content.
 * It can be used in both the full CardDetailsScreen and the adaptive layout's detail pane.
 *
 * @param card The card to display
 * @param availableLabels Available labels for the board
 * @param availableUsers Available users for the board
 * @param activities Card activities
 * @param isLoadingActivity Whether activities are being loaded
 * @param comments Card comments
 * @param isLoadingComments Whether comments are being loaded
 * @param attachments Card attachments
 * @param isLoadingAttachments Whether attachments are being loaded
 * @param serverUrl Server URL for loading attachments
 * @param authHeader Authentication header for loading attachments
 * @param boardId Board ID for attachment loading
 * @param description Current description state
 * @param onDescriptionChange Callback when description changes
 * @param onMarkAsDone Callback when mark as done is triggered
 * @param onArchiveCard Callback when archive card is triggered
 * @param onUnarchiveCard Callback when unarchive card is triggered
 * @param onToggleLabel Callback when a label is toggled
 * @param onAssignUser Callback when a user is assigned
 * @param onUnassignUser Callback when a user is unassigned
 * @param onDueDateChange Callback when due date changes
 * @param onAddAttachment Callback when add attachment is triggered
 * @param onDeleteAttachment Callback when an attachment is deleted
 * @param onAddComment Callback when a comment is added
 * @param onDeleteComment Callback when a comment is deleted
 * @param onLoadActivity Callback to load activities
 * @param onLoadComments Callback to load comments
 * @param onLoadAttachments Callback to load attachments
 * @param initialTabIndex Initial tab to show (default 0 = Details)
 */
@Composable
fun CardDetailsContent(
    card: Card,
    availableLabels: List<Label>,
    availableUsers: List<Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    activityLoadFailed: Boolean = false,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    commentsLoadFailed: Boolean = false,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    attachmentsLoadFailed: Boolean = false,
    serverUrl: String,
    authHeader: String,
    /** Quién soy, para que mis comentarios salgan como míos en la conversación. */
    currentUserId: String? = null,
    boardId: Int,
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
    onColorChange: (String?) -> Unit,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    onAddComment: (String, Int?) -> Unit,
    onDeleteComment: (Int) -> Unit,
    onLoadActivity: () -> Unit,
    onLoadComments: () -> Unit,
    onLoadAttachments: () -> Unit,
    initialTabIndex: Int = 0,
    /** AND-744: pegar imagen del portapapeles. Null en las plataformas que no lo traen. */
    onPasteImage: (() -> Unit)? = null,
    canPasteImage: Boolean = false,
    isUploadingAttachment: Boolean = false,
    /**
     * La cabecera de la tarjeta. Entra como ranura y NO se pinta aquí arriba a pelo: se le pasa a
     * la pestaña activa para que la dibuje dentro de SU scroll. Puesta fuera se quedaba fija y
     * sólo se desplazaba el contenido de la pestaña — en un móvil, una ventanita al final.
     */
    hero: @Composable () -> Unit = {}
) {
    var selectedTabIndex by remember { mutableIntStateOf(initialTabIndex) }
    // Un scroll por pestaña, vivo mientras la tarjeta esté abierta: al cambiar de pestaña y volver,
    // cada una sigue donde estaba (antes Comments volvía arriba del todo; autopass 2026-10-07).
    // Atados a la tarjeta: en la tablet se cambia de tarjeta sin salir de esta pantalla.
    val detailsScroll = remember(card.id) { androidx.compose.foundation.ScrollState(0) }
    val filesList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }
    val commentsList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }
    val activityList = remember(card.id) { androidx.compose.foundation.lazy.LazyListState() }
    var localDescription by remember(description) { mutableStateOf(description) }

    // Todo lo que va por encima del contenido de la pestaña. Se lo lleva la pestaña dentro de su
    // scroll, así que la página se desplaza entera y la cabecera se va hacia arriba.
    val header: @Composable () -> Unit = {
        Column {
            hero()

            // Modified and Created info
            Text(
            text = "Modified ${DateUtils.formatTimestamp(card.lastModified)} · Created ${DateUtils.formatTimestamp(card.createdAt)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // Vista previa del enlace, si la tarjeta salió de uno. Va aquí, entre la línea de fechas y
        // las pestañas, que es donde la pone la web.
        CardLinkPreview(card = card, authHeader = authHeader)

        // La acción principal va ENCIMA de las pestañas, no dentro de una de ellas: marcar una
        // tarjeta como hecha no es un detalle más de la pestaña Details, es lo que se viene a
        // hacer. Estaba enterrada al final de esa pestaña.
        if (!card.archived) {
            MarkAsDoneButton(
                isDone = !card.done.isNullOrEmpty(),
                onMarkAsDone = onMarkAsDone,
                onArchive = onArchiveCard,
            )
        }

        // Pestañas del lienzo: pastilla en el icono, etiqueta debajo y un contador en las que
        // lo tienen. Antes era un `TabRow` de iconos sueltos, sin texto: cuatro símbolos y a
        // adivinar cuál era cuál — y sin decir cuántos adjuntos o comentarios hay sin entrar.
        CardDetailTabs(
            selected = selectedTabIndex,
            attachmentCount = card.attachmentCount ?: attachments.size,
            commentCount = if (comments.isNotEmpty()) comments.size else card.commentsCount,
            onSelect = { index ->
                selectedTabIndex = index
                when (index) {
                    1 -> onLoadAttachments()
                    2 -> onLoadComments()
                    3 -> onLoadActivity()
                }
            }
        )

        }
    }

    when (selectedTabIndex) {
            0 -> DetailsTabContent(
                header = header,
                scrollState = detailsScroll,
                card = card,
                availableLabels = availableLabels,
                availableUsers = availableUsers,
                description = localDescription,
                onDescriptionChange = {
                    localDescription = it
                    onDescriptionChange(it)
                },
                onMarkAsDone = onMarkAsDone,
                onArchiveCard = onArchiveCard,
                onUnarchiveCard = onUnarchiveCard,
                onToggleLabel = onToggleLabel,
                onAssignUser = onAssignUser,
                onUnassignUser = onUnassignUser,
                onDueDateChange = onDueDateChange,
                onStartDateChange = onStartDateChange,
                onColorChange = onColorChange
            )
            1 -> AttachmentsTabContent(
                header = header,
                listState = filesList,
                attachments = attachments,
                isLoading = isLoadingAttachments,
                loadFailed = attachmentsLoadFailed,
                serverUrl = serverUrl,
                authHeader = authHeader,
                boardId = boardId,
                cardId = card.id,
                stackId = card.stackId,
                onAddAttachment = onAddAttachment,
                onDeleteAttachment = onDeleteAttachment,
                onPasteImage = onPasteImage,
                canPasteImage = canPasteImage,
                isUploading = isUploadingAttachment
            )
            2 -> CommentsTabContent(
                header = header,
                listState = commentsList,
                comments = comments,
                isLoading = isLoadingComments,
                loadFailed = commentsLoadFailed,
                currentUserId = currentUserId,
                onAddComment = onAddComment,
                onDeleteComment = onDeleteComment
            )
            3 -> ActivityTabContent(
                header = header,
                listState = activityList,
                activities = activities,
                isLoading = isLoadingActivity,
                loadFailed = activityLoadFailed
            )
        }
}

/** Una pestaña del detalle de la card: icono, etiqueta y, si procede, cuántos hay. */
private data class CardTab(
    val icon: ImageVector,
    val label: String,
    val count: Int? = null,
)

@Composable
private fun CardDetailTabs(
    selected: Int,
    attachmentCount: Int,
    commentCount: Int,
    onSelect: (Int) -> Unit,
) {
    val tabs = listOf(
        CardTab(Icons.AutoMirrored.Outlined.Article, "Details"),
        CardTab(Icons.Outlined.AttachFile, "Files", attachmentCount.takeIf { it > 0 }),
        CardTab(Icons.AutoMirrored.Outlined.Comment, "Comments", commentCount.takeIf { it > 0 }),
        CardTab(Icons.Outlined.Bolt, "Activity"),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { index, tab ->
            val on = index == selected
            // La pastilla se ensancha al seleccionarse, que es el indicador: no hay subrayado.
            val pillWidth by animateDpAsState(
                targetValue = if (on) 62.dp else 48.dp,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "tabPill",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    // Por nombre y no por índice: los E2E que las buscaban por
                    // `contentDescription` se rompían en cuanto una pestaña cambiaba de etiqueta
                    // («Attachments» pasó a «Files» al rediseñarlas).
                    .testTag("card_tab_${tab.label.lowercase()}")
                    .clickable { onSelect(index) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .width(pillWidth)
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (on) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(21.dp),
                            tint = if (on) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (tab.count != null) {
                        Text(
                            text = if (tab.count > 99) "99+" else tab.count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-2).dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = tab.label,
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Botón partido de la acción principal, del lienzo: la acción a la izquierda y su menú a la
 * derecha. El menú lleva «Archive card», que es lo que se suele hacer justo después de darla por
 * hecha y que si no habría que ir a buscar al ⋮.
 */
@Composable
private fun MarkAsDoneButton(
    isDone: Boolean,
    onMarkAsDone: () -> Unit,
    onArchive: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val container = if (isDone) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }
    val content = if (isDone) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                .background(container)
                .clickable(onClick = onMarkAsDone),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isDone) Icons.Outlined.TaskAlt else Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = content,
            )
            Text(
                text = if (isDone) "Completed" else "Mark as done",
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp,
                color = content,
            )
        }
        Box {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 56.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp))
                    .background(container)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "More actions",
                    tint = content,
                )
            }
            AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                AppDropdownMenuItem(
                    text = "Archive card",
                    icon = Icons.Outlined.Archive,
                    onClick = {
                        menuOpen = false
                        onArchive()
                    }
                )
            }
        }
    }
}
