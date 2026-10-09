package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.cardLinkOf
import com.desarrollodroide.nextcloudapps.model.deck.displayTitleOf
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage as AuthImage

/**
 * Alpha of the card-colour tint painted over the card surface. Kept low so body text stays on a
 * near-neutral background (contrast + dark mode) while the card still reads as "coloured" at a
 * glance. Tune to taste; 0f disables the tint and leaves only the leading strip.
 */
private const val CARD_COLOR_TINT_ALPHA = 0.10f

/** Width of the solid card-colour strip on the card's leading edge. */
private val CardColorStripWidth = 8.dp

/** Tamaño del botón de enlace en línea, en `em`: crece con la letra del título. */
private val LINK_CHIP_SIZE = 1.5.em

/** Hueco del botón de enlace dentro del texto del título. */
private const val LINK_ICON_ID = "cardLink"

/** Tope de líneas del título en la tarjeta del tablero. Ver el comentario donde se usa. */
private const val TITLE_MAX_LINES = 4

@Composable
fun CardItem(
    card: Card,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    boardId: Int = 0,
    isCompact: Boolean = false,
    showImages: Boolean = true,
    maxImageCount: Int = 3,
    cardMenuActions: CardMenuActions? = null,
    onClick: () -> Unit
) {
    val imageAttachments = remember(card.attachments) {
        AttachmentUtils.getPreviewImages(card.attachments, maxImageCount)
    }
    val hasImages = imageAttachments.isNotEmpty()

    val isDone = !card.done.isNullOrEmpty()
    val isArchived = card.archived
    
    // Check if current user is assigned to this card
    val isCurrentUserAssigned = remember(card.assignedUsers, currentUserId) {
        currentUserId?.let { userId ->
            card.assignedUsers?.any { it.participant.uid == userId } == true
        } ?: false
    }

    // Pre-calculate if we should show images to reserve space
    val shouldShowImagePreview = showImages && hasImages && boardId != 0

    // Per-card colour (Deck 1.18.0+): parsed once, drawn as a tint + a leading strip.
    val cardColor = remember(card.color) {
        card.color?.takeIf { it.isNotBlank() }?.let { ColorUtils.parseColorString(it) }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            // surfaceContainerHigh stands above the section card
            // (surfaceContainer) without using elevation, matching the
            // flat M3 style used across the rest of the app.
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box {
            // Gradient overlay for visual depth
            if (!isDone && !isArchived) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.02f)
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                )
            }

            // Per-card colour: a light tint over the whole surface + a solid leading strip.
            cardColor?.let { colour ->
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            color = colour.copy(alpha = CARD_COLOR_TINT_ALPHA),
                            shape = RoundedCornerShape(16.dp)
                        )
                )

                Box(
                    modifier = Modifier.matchParentSize(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(CardColorStripWidth)
                            .background(colour)
                    )
                }
            }

            Column {
                // Always reserve space for images if they should be shown
                if (shouldShowImagePreview) {
                    ImagePreviewPlaceholder(
                        imageAttachments = imageAttachments,
                        card = card,
                        boardId = boardId,
                        serverUrl = serverUrl,
                        authHeader = authHeader
                    )
                }

                // Card content section
                CardContentSection(
                    card = card,
                    isCompact = isCompact,
                    isDone = isDone,
                    isArchived = isArchived,
                    isCurrentUserAssigned = isCurrentUserAssigned,
                    cardMenuActions = cardMenuActions
                )
            }
        }
    }
}

@Composable
private fun ImagePreviewPlaceholder(
    imageAttachments: List<Attachment>,
    card: Card,
    boardId: Int,
    serverUrl: String,
    authHeader: String
) {
    val imageHeight = 100  // Fixed height for all image previews
    val imagePreviewWidth = when (imageAttachments.size) {
        1 -> 1024    // Full width for single image
        2 -> 512    // Half width for two images
        else -> 340 // Third width for three images
    }

    // Reserve fixed height space
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(imageHeight.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            imageAttachments.forEach { attachment ->
                val imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl = serverUrl,
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id,
                    attachmentId = attachment.id,
                    attachment = attachment,
                    width = imagePreviewWidth,
                    height = 0 // Request width-based scaling to preserve aspect ratio (avoid server crop)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    // Placeholder background while loading
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    )

                    AuthImage(
                        url = imageUrl,
                        contentDescription = "Card attachment",
                        authToken = authHeader,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                        showLoadingIndicator = false, // Don't show spinner, the placeholder is enough
                        showErrorIcon = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CardContentSection(
    card: Card,
    isCompact: Boolean,
    isDone: Boolean,
    isArchived: Boolean,
    isCurrentUserAssigned: Boolean,
    cardMenuActions: CardMenuActions?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isCompact) 10.dp else 14.dp,
                vertical = if (isCompact) 10.dp else 12.dp
            )
    ) {
        // El enlace de la tarjeta, si lleva alguno: en compacto no cabe el botón.
        val cardLink = if (isCompact) null else cardLinkOf(card)

        // Title row with due date icon (in compact mode), link button and menu button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // El 🔗 va DENTRO del texto, y es un botón.
            //
            // Cuarta colocación, y la de antes es la que explica ésta: como icono aparte al lado
            // del ⋯, los dos juntos reservaban una columna para **todo el alto del título**, así
            // que un título de cuatro líneas perdía tres líneas de ancho por dos iconos que sólo
            // ocupan una. En línea no reserva nada: fluye con el texto y crece con la letra.
            //
            // El precio es el área táctil: un hueco en línea no puede pasar del alto de la línea,
            // así que son ~24dp en vez de los 48dp de rigor. Fallar el toque abre el detalle de la
            // tarjeta, que no es grave.
            val titleText = buildAnnotatedString {
                if (cardLink != null) {
                    appendInlineContent(LINK_ICON_ID, "\uD83D\uDD17")
                    // Espacio que no parte: con uno normal, un título de una sola palabra larga
                    // («number-flow-react-native/…») bajaba entero y dejaba la marca sola arriba.
                    append('\u00A0')
                }
                append(displayTitleOf(card))
            }
            val linkInlineContent = if (cardLink == null) emptyMap() else mapOf(
                LINK_ICON_ID to InlineTextContent(
                    Placeholder(
                        width = LINK_CHIP_SIZE,
                        height = LINK_CHIP_SIZE,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                    )
                ) {
                    // Círculo tonal: es lo que dice «esto se pulsa». La web lo lleva plano porque
                    // en escritorio el hover ya avisa, y en el móvil no hay hover.
                    //
                    // `openUrl` (core/common) y no `uriHandler.openUri`: la URL sale de una tarjeta
                    // que puede haber escrito cualquiera, y allí está la allowlist http/https
                    // (O5-P0-3).
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { openUrl(cardLink) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = "Open link",
                            modifier = Modifier.fillMaxSize(0.62f),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            )

            Text(
                // Si el título es sólo una URL y el servidor ha resuelto el enlace, se enseña el
                // título de la página — como la web. Lo que edita el usuario sigue siendo el
                // título de verdad; esto es sólo lo que se pinta.
                text = titleText,
                inlineContent = linkInlineContent,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    isArchived -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.onSurface
                },
                // Se recorta: al resolver el enlace, el título de una tarjeta-enlace pasa a ser el
                // de la página, y ésos son larguísimos — el de GitHub ocupaba 16 líneas y se comía
                // la columna entera. El título completo está en el detalle.
                maxLines = if (isCompact) 1 else TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )

            // Due date icon (only in compact mode)
            if (isCompact && card.duedate != null) {
                val iconColor = if (isDone) {
                    Color(0xFF4CAF50)
                } else {
                    val proximityLevel = remember(card.duedate) {
                        DateUtils.getProximityLevel(card.duedate)
                    }
                    DateColors.getProximityColors(proximityLevel, 1f).second
                }

                val isToday = remember(card.duedate) {
                    DateUtils.isToday(card.duedate)
                }

                Icon(
                    imageVector = if (isToday) Icons.Outlined.Schedule else Icons.Outlined.Event,
                    contentDescription = "Due date",
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 6.dp),
                    tint = iconColor
                )
            }

            // Menu button — sólo si hay algo que abrir.
            //
            // `ABS-05`: antes, cuando `cardMenuActions` venía a `null`, se pintaba igualmente un ⋮
            // con `onClick = { /* TODO: Card options */ }`. Se veía, se pulsaba y no pasaba nada,
            // en CADA tarjeta de *Upcoming Cards* (`UpcomingCardsContent.kt:303` y
            // `UpcomingCardsScreen.kt:352` no pasan el parámetro) y en las pestañas de tablero
            // (`BoardTabsContent.kt:199`, que pasa `null` a posta).
            //
            // No lo cazó ningún test porque los catálogos se derivan del ViewModel, y un botón
            // cuyo handler es un `TODO` no tiene método en el ViewModel que enumerar. Misma regla
            // que en el login (`AppLinks`): antes que un control que engaña, ninguno.
            //
            // Cablear el menú en Upcoming Cards es otra cosa —hace falta decidir qué acciones
            // tienen sentido fuera de un tablero— y va aparte.
            if (cardMenuActions != null) {
                CardOptionsMenu(
                    isCardDone = isDone,
                    isCardArchived = isArchived,
                    isCurrentUserAssigned = isCurrentUserAssigned,
                    onCardDetails = { cardMenuActions.onCardDetails(card) },
                    onEditTitle = { cardMenuActions.onEditTitle(card) },
                    onAssignToMe = { cardMenuActions.onAssignToMe(card) },
                    onUnassignMyself = { cardMenuActions.onUnassignMyself(card) },
                    onToggleMarkDone = { cardMenuActions.onToggleMarkDone(card) },
                    onMoveCopyCard = { cardMenuActions.onMoveCopyCard(card) },
                    onArchiveCard = { cardMenuActions.onArchiveCard(card) },
                    onUnarchiveCard = { cardMenuActions.onUnarchiveCard(card) },
                    onDeleteCard = { cardMenuActions.onDeleteCard(card) }
                )
            }
        }

        // Archived badge
        if (isArchived) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFFFF9800).copy(alpha = 0.15f)
            ) {
                Text(
                    text = "Archived",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFFF9800),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        // Indicators section — only show spacer + indicators if the card has something to display
        val hasIndicators = isDone ||
            !card.labels.isNullOrEmpty() ||
            (!isDone && card.duedate != null) ||
            (card.attachmentCount ?: 0) > 0 ||
            card.commentsCount > 0 ||
            !card.description.isNullOrBlank() ||
            !card.assignedUsers.isNullOrEmpty()

        if (hasIndicators) {
            Spacer(modifier = Modifier.height(if (isCompact) 6.dp else 10.dp))

            CardIndicators(
                card = card,
                isDone = isDone,
                isCompact = isCompact
            )
        }
    }
}

@Preview
@Composable
fun CardItemWithMenuPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFF1F8E9)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                CardItem(
                    card = DeckPreviewData.sampleCard,
                    authHeader = "Basic dummy-token",
                    serverUrl = "https://example.com",
                    currentUserId = "testUser",
                    boardId = 1,
                    isCompact = false,
                    cardMenuActions = object : CardMenuActions {
                        override fun onCardDetails(card: Card) = Unit
                        override fun onEditTitle(card: Card) = Unit
                        override fun onAssignToMe(card: Card) = Unit
                        override fun onUnassignMyself(card: Card) = Unit
                        override fun onToggleMarkDone(card: Card) = Unit
                        override fun onMoveCopyCard(card: Card) = Unit
                        override fun onArchiveCard(card: Card) = Unit
                        override fun onDeleteCard(card: Card) = Unit
                    },
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardItemCompactPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFE3F2FD)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                CardItem(
                    card = DeckPreviewData.sampleCard,
                    authHeader = "Basic dummy-token",
                    serverUrl = "https://example.com",
                    isCompact = true,
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardItemNormalPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFF3E5F5)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                CardItem(
                    card = DeckPreviewData.sampleCard,
                    authHeader = "Basic dummy-token",
                    serverUrl = "https://example.com",
                    isCompact = false,
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardItemCompactSimplePreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFE8F5E8)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                CardItem(
                    card = DeckPreviewData.sampleCardSimple,
                    authHeader = "Basic dummy-token",
                    serverUrl = "https://example.com",
                    isCompact = true,
                    onClick = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardItemNormalSimplePreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFFFF3E0)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                CardItem(
                    card = DeckPreviewData.sampleCardSimple,
                    authHeader = "Basic dummy-token",
                    serverUrl = "https://example.com",
                    isCompact = false,
                    onClick = {}
                )
            }
        }
    }
}