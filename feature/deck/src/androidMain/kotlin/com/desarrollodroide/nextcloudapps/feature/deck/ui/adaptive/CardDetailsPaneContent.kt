package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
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

/**
 * Card details pane content for the detail pane in the adaptive layout.
 * Shows the card's details with all editing functionality.
 *
 * @param cardId The ID of the card to display
 * @param viewModel ViewModel for board content
 * @param onBackClick Callback when back is pressed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailsPaneContent(
    cardId: Int,
    viewModel: BoardContentViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    // Si hay una escritura en vuelo, la cabecera lo enseña: tocar una etiqueta y no ver nada
    // durante segundos es indistinguible de que la app se haya colgado.
    val isSavingCard by viewModel.isSavingCard.collectAsState()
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

    // AND-744: adjuntar desde el portapapeles (y, ya que la ruta de subida es la
    // misma, estrenar el botón «Add attachment», que era un TODO desde siempre).
    val context = LocalContext.current
    val clipboardHasImage = rememberClipboardHasImage()
    var isUploadingAttachment by remember { mutableStateOf(false) }
    // Los comentarios no pasan por el ViewModel, así que su «en vuelo» se cuenta aquí y se suma al
    // de la tarjeta: para el usuario es la misma espera y merece el mismo aviso.
    var commentWrites by remember { mutableIntStateOf(0) }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    if (card == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Card not found")
        }
        return
    }

    // Subir un fichero como adjunto. Se comparte entre el portapapeles y el selector
    // del sistema porque la única diferencia entre los dos es de dónde salen los bytes.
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

    attachmentError?.let { message ->
        LaunchedEffect(message) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            attachmentError = null
        }
    }

    // State for description and title
    var description by remember(card.description) { mutableStateOf(card.description ?: "") }
    var title by remember(card.title) { mutableStateOf(card.title) }
    val isArchived = card.archived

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

        // QA-A5-12: este panel no tenía `SnackbarHost`, así que los errores del detalle —etiquetas
        // que no se pueden poner, un 4xx al guardar, un título demasiado largo— no se veían: salían
        // tarde al volver al tablero, o nunca si otro éxito ponía `error` a null por el camino.
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(uiState.error) {
            uiState.error?.let { mensaje ->
                snackbarHostState.showSnackbar(message = mensaje, duration = SnackbarDuration.Long)
                viewModel.clearError()
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        currentUserId = sessionInfo?.username.orEmpty(),
                        boardId = boardId,
                        description = description,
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
                        onPasteImage = { uploadAttachment(readClipboardImage(context)) },
                        canPasteImage = clipboardHasImage,
                        isUploadingAttachment = isUploadingAttachment,
                        hero = {
                            CardDetailHero(
                                card = card,
                                title = title,
                                onTitleChange = {
                                    title = it
                                    viewModel.updateCardTitle(card, it)
                                },
                                onBack = onBackClick,
                                isSaving = isSavingCard || commentWrites > 0 ||
                                    isUploadingAttachment,
                                // La miga «tablero › lista». En la tablet los dos paneles se ven
                                // a la vez y el tablero está ahí al lado, pero la lista NO: la
                                // tarjeta no dice de qué pila viene si no se pinta aquí.
                                boardTitle = uiState.board?.title,
                                stackTitle = uiState.stacks
                                    .firstOrNull { it.id == card.stackId }?.title,
                                readOnly = isArchived
                            )
                        },
                        onDeleteAttachment = { attachmentId ->
                            // El tipo va en la RUTA en la API v1.1, así que hay que pasarlo.
                            val attachmentType = attachments.find { it.id == attachmentId }?.type
                                ?: "deck_file"
                            coroutineScope.launch {
                                viewModel.deleteAttachment(cardId, card.stackId, attachmentId, attachmentType)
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
            }
        }
    }
}
