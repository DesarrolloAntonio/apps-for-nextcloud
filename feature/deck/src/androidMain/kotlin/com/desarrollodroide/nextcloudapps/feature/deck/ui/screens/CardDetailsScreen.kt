package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.PickedFile
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.readPickedFile
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details.CardDetailHero
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsContent
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun CardDetailsScreen(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val isSavingCard by viewModel.isSavingCard.collectAsState()
    // Los comentarios no pasan por el ViewModel, así que su «en vuelo» se cuenta aquí y se suma al
    // de la tarjeta: para el usuario es la misma espera y merece el mismo aviso.
    var commentWrites by remember { mutableIntStateOf(0) }
    val card = viewModel.getCardById(cardId)
    val availableLabels = uiState.board?.labels ?: emptyList()
    val availableUsers = viewModel.getAvailableBoardUsers()
    val coroutineScope = rememberCoroutineScope()

    // Session for image loading
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = remember { sessionInfo?.authHeader.orEmpty() }
    val serverUrl = sessionInfo?.baseUrl.orEmpty()
    val boardId = uiState.board?.id ?: 0

    // Activity state
    var activities by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var isLoadingActivity by remember { mutableStateOf(false) }
    var activityLoadFailed by remember { mutableStateOf(false) }

    // Comments state
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var isLoadingComments by remember { mutableStateOf(false) }
    var commentsLoadFailed by remember { mutableStateOf(false) }

    // Attachments state
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var isLoadingAttachments by remember { mutableStateOf(false) }
    var attachmentsLoadFailed by remember { mutableStateOf(false) }

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Card not found")
        }
        return
    }

    // F30 (QA 2026-11-13): abierto desde Upcoming, «Add attachment» era un TODO y no hacía nada;
    // el panel del tablero ya tenía la subida. Misma ruta aquí. Y esta pantalla no tenía dónde
    // enseñar los errores del ViewModel (QA-A5-12 sólo arregló el panel): se dicen con un Toast.
    val context = LocalContext.current
    var isUploadingAttachment by remember { mutableStateOf(false) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    val uploadAttachment: (PickedFile?) -> Unit = { picked ->
        if (picked == null) {
            attachmentError = "Couldn't read that file"
        } else {
            isUploadingAttachment = true
            coroutineScope.launch {
                viewModel.uploadAttachment(cardId, card.stackId, picked.fileName, picked.bytes)
                    .onSuccess { attachments = attachments + it }
                    .onFailure { attachmentError = it.message ?: "Upload failed" }
                isUploadingAttachment = false
            }
        }
    }
    val pickFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAttachment(readPickedFile(context, uri))
    }
    val avisoPendiente = attachmentError ?: uiState.error
    LaunchedEffect(avisoPendiente) {
        avisoPendiente?.let { mensaje ->
            Toast.makeText(context, mensaje, Toast.LENGTH_LONG).show()
            attachmentError = null
            viewModel.clearError()
        }
    }

    // State for description
    var description by remember(card.description) { mutableStateOf(card.description ?: "") }
    var title by remember(card.title) { mutableStateOf(card.title) }
    val isArchived = card.archived

    // La miga «tablero › lista». El detalle vive dentro del tablero, así que los dos títulos
    // están a mano en el mismo `uiState`; la cabecera los aceptaba desde el principio y nadie se
    // los pasaba.
    val stackTitle = uiState.stacks.firstOrNull { it.id == card.stackId }?.title

    CardDetailsScreenContent(
        card = card,
        title = title,
        isArchived = isArchived,
        boardTitle = uiState.board?.title,
        stackTitle = stackTitle,
        availableLabels = availableLabels,
        availableUsers = availableUsers,
        activities = activities,
        isLoadingActivity = isLoadingActivity,
        activityLoadFailed = activityLoadFailed,
        comments = comments,
        isLoadingComments = isLoadingComments,
        commentsLoadFailed = commentsLoadFailed,
        attachments = attachments,
        isLoadingAttachments = isLoadingAttachments,
        attachmentsLoadFailed = attachmentsLoadFailed,
        serverUrl = serverUrl,
        authHeader = authHeader,
        currentUserId = sessionInfo?.username.orEmpty(),
        isSaving = isSavingCard || commentWrites > 0 || isUploadingAttachment,
        boardId = boardId,
        description = description,
        onBackClick = onBackClick,
        onTitleChange = { newTitle ->
            title = newTitle
            viewModel.updateCardTitle(card, newTitle)
        },
        onDescriptionChange = { newDescription ->
            description = newDescription
            viewModel.updateCardDescription(cardId, card.stackId, newDescription)
        },
        onMarkAsDone = {
            val isDone = !card.done.isNullOrEmpty()
            viewModel.toggleCardDone(cardId, card.stackId, isDone)
        },
        onArchiveCard = {
            viewModel.archiveCard(cardId, card.stackId)
        },
        onUnarchiveCard = {
            viewModel.unarchiveCard(cardId, card.stackId)
        },
        onToggleLabel = { label ->
            val cardLabels = card.labels ?: emptyList()
            val isAssigned = cardLabels.any { it.id == label.id }
            if (isAssigned) {
                viewModel.removeLabelFromCard(card.stackId, cardId, label.id)
            } else {
                viewModel.assignLabelToCard(card.stackId, cardId, label.id)
            }
        },
        onAssignUser = { user ->
            viewModel.assignUserToCard(cardId, card.stackId, user)
        },
        onUnassignUser = { userId ->
            viewModel.unassignUserFromCard(cardId, card.stackId, userId)
        },
        onDueDateChange = { dueDate ->
            viewModel.updateCardDueDate(cardId, card.stackId, dueDate)
        },
        onStartDateChange = { startDate ->
            viewModel.updateCardStartDate(cardId, card.stackId, startDate)
        },
        onColorChange = { colorHex ->
            viewModel.setCardColor(card, colorHex)
        },
        onAddAttachment = { pickFileLauncher.launch("*/*") },
        onDeleteAttachment = { attachmentId ->
            coroutineScope.launch {
                viewModel.deleteAttachment(cardId, card.stackId, attachmentId)
                    .onSuccess {
                        attachments = attachments.filter { it.id != attachmentId }
                    }
            }
        },
        onAddComment = { message, parentId ->
            coroutineScope.launch {
                commentWrites++
                try {
                    viewModel.createComment(cardId, message, parentId)
                        .onSuccess { newComment ->
                            comments = listOf(newComment) + comments
                        }
                } finally {
                    commentWrites--
                }
            }
        },
        onDeleteComment = { commentId ->
            coroutineScope.launch {
                commentWrites++
                try {
                    viewModel.deleteComment(cardId, commentId)
                        .onSuccess {
                            comments = comments.filter { it.id != commentId }
                        }
                } finally {
                    commentWrites--
                }
            }
        },
        onLoadActivity = {
            // F7/F31 (QA 2026-11-13): se pedía sólo la primera vez y con la lista vacía, así que
            // lo que otro dispositivo añadiera no llegaba hasta reabrir la tarjeta; y un fallo
            // dejaba «todavía no hay» como si la tarjeta no tuviera nada. Ahora se recarga cada
            // vez que se abre la pestaña (sin spinner si ya hay algo que enseñar) y el fallo se dice.
            if (!isLoadingActivity) {
                isLoadingActivity = activities.isEmpty()
                coroutineScope.launch {
                    viewModel.getCardActivity(cardId)
                        .onSuccess { activities = it; activityLoadFailed = false }
                        .onFailure { activityLoadFailed = true } // F45: lo dice la propia pestaña
                    isLoadingActivity = false
                }
            }
        },
        onLoadComments = {
            // F7/F31 (QA 2026-11-13): se pedía sólo la primera vez y con la lista vacía, así que
            // lo que otro dispositivo añadiera no llegaba hasta reabrir la tarjeta; y un fallo
            // dejaba «todavía no hay» como si la tarjeta no tuviera nada. Ahora se recarga cada
            // vez que se abre la pestaña (sin spinner si ya hay algo que enseñar) y el fallo se dice.
            if (!isLoadingComments) {
                isLoadingComments = comments.isEmpty()
                coroutineScope.launch {
                    viewModel.getComments(cardId)
                        .onSuccess { comments = it; commentsLoadFailed = false }
                        .onFailure { commentsLoadFailed = true } // F45: lo dice la propia pestaña
                    isLoadingComments = false
                }
            }
        },
        onLoadAttachments = {
            // F7/F31 (QA 2026-11-13): se pedía sólo la primera vez y con la lista vacía, así que
            // lo que otro dispositivo añadiera no llegaba hasta reabrir la tarjeta; y un fallo
            // dejaba «todavía no hay» como si la tarjeta no tuviera nada. Ahora se recarga cada
            // vez que se abre la pestaña (sin spinner si ya hay algo que enseñar) y el fallo se dice.
            if (!isLoadingAttachments) {
                isLoadingAttachments = attachments.isEmpty()
                coroutineScope.launch {
                    viewModel.getAttachments(cardId, card.stackId)
                        .onSuccess { attachments = it; attachmentsLoadFailed = false }
                        .onFailure { attachmentsLoadFailed = true } // F45: lo dice la propia pestaña
                    isLoadingAttachments = false
                }
            }
        }
    )
}

/**
 * Internal wrapper composable that provides the Scaffold with TopAppBar
 * and uses the reusable CardDetailsContent from the content package.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardDetailsScreenContent(
    card: com.desarrollodroide.nextcloudapps.model.deck.Card,
    title: String,
    isArchived: Boolean,
    availableLabels: List<com.desarrollodroide.nextcloudapps.model.deck.Label>,
    availableUsers: List<com.desarrollodroide.nextcloudapps.model.deck.Owner>,
    activities: List<Activity>,
    isLoadingActivity: Boolean,
    activityLoadFailed: Boolean,
    comments: List<Comment>,
    isLoadingComments: Boolean,
    commentsLoadFailed: Boolean,
    attachments: List<Attachment>,
    isLoadingAttachments: Boolean,
    attachmentsLoadFailed: Boolean,
    serverUrl: String,
    authHeader: String,
    /** Quién soy, para que mis comentarios salgan como míos en la conversación. */
    currentUserId: String? = null,
    /** Hay una escritura de la tarjeta en vuelo contra el servidor. */
    isSaving: Boolean = false,
    boardId: Int,
    /** «Tablero › Lista» de la cabecera. Nulos, la miga no se pinta. */
    boardTitle: String? = null,
    stackTitle: String? = null,
    description: String,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onMarkAsDone: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onToggleLabel: (com.desarrollodroide.nextcloudapps.model.deck.Label) -> Unit,
    onAssignUser: (com.desarrollodroide.nextcloudapps.model.deck.Owner) -> Unit,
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
    onLoadAttachments: () -> Unit
) {
    var localTitle by remember(title) { mutableStateOf(title) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradient
        // Sin `GradientBackground()`: el degradado pintaba la página de rosa pálido arriba a
        // melocotón abajo, y con la paleta terracota eso se sumaba al tinte de las superficies —
        // dos tintes encima del otro. El lienzo pinta `surface` plano. (En News ya se había
        // quitado por lo mismo: «to avoid double-tinting».)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            // Sólo el hueco de ABAJO. Arriba lo gestiona la propia cabecera, que se mete debajo
            // de la barra de estado a propósito para que su color llegue al borde de la pantalla;
            // dejando que el Scaffold lo reservara también, salían dos huecos y la cabecera
            // quedaba flotando con una franja de fondo encima.
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
SelectionContainer {
                    CardDetailsContent(
                        card = card,
                        availableLabels = availableLabels,
                        availableUsers = availableUsers,
                        activities = activities,
                        isLoadingActivity = isLoadingActivity,
                        activityLoadFailed = activityLoadFailed,
                        comments = comments,
                        isLoadingComments = isLoadingComments,
                        commentsLoadFailed = commentsLoadFailed,
                        attachments = attachments,
                        isLoadingAttachments = isLoadingAttachments,
                        attachmentsLoadFailed = attachmentsLoadFailed,
                        serverUrl = serverUrl,
                        authHeader = authHeader,
                        currentUserId = currentUserId,
                        boardId = boardId,
                        description = description,
                        onDescriptionChange = onDescriptionChange,
                        onMarkAsDone = onMarkAsDone,
                        onArchiveCard = onArchiveCard,
                        onUnarchiveCard = onUnarchiveCard,
                        onToggleLabel = onToggleLabel,
                        onAssignUser = onAssignUser,
                        onUnassignUser = onUnassignUser,
                        onDueDateChange = onDueDateChange,
                        onStartDateChange = onStartDateChange,
                        onColorChange = onColorChange,
                        onAddAttachment = onAddAttachment,
                        onDeleteAttachment = onDeleteAttachment,
                        onAddComment = onAddComment,
                        onDeleteComment = onDeleteComment,
                        onLoadActivity = onLoadActivity,
                        onLoadComments = onLoadComments,
                        onLoadAttachments = onLoadAttachments,
                        hero = {
                            CardDetailHero(
                                card = card,
                                title = localTitle,
                                onTitleChange = {
                                    if (it.length <= 255) {
                                        localTitle = it
                                        onTitleChange(it)
                                    }
                                },
                                onBack = onBackClick,
                                isSaving = isSaving,
                                boardTitle = boardTitle,
                                stackTitle = stackTitle,
                                readOnly = isArchived
                            )
                        }
                    )
                }
            }
        }
    }
}
