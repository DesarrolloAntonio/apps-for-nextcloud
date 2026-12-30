package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.LocalDeckSession
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.cardLinkOf
import com.desarrollodroide.nextcloudapps.model.deck.displayTitleOf

/**
 * Alpha of the card-colour tint painted over the card surface. Kept low so body text stays on a
 * near-neutral background (contrast + dark mode) while the card still reads as "coloured" at a
 * glance. Tune to taste; 0f disables the tint and leaves only the leading strip.
 */
private const val CARD_COLOR_TINT_ALPHA = 0.10f

/** Width of the solid card-colour strip on the card's leading edge. */
private val CardColorStripWidth = 8.dp

/** Size of the inline link button, in `em`: it grows with the title font. */
private val LINK_CHIP_SIZE = 1.5.em

/** Gap of the link button inside the title text. */
private const val LINK_ICON_ID = "cardLink"

/** Maximum title lines in the board card. See the comment where it is used. */
private const val TITLE_MAX_LINES = 4

/**
 * A card, on the board and in the upcoming cards.
 *
 * @param isCompact only the title and what fits in one more line.
 * @param showImages the images it has attached, above the title.
 * @param menuActions null on a board that can only be read: there is no ⋮, because one that does nothing is worse.
 */
@Composable
fun CardItem(
    card: Card,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    showImages: Boolean = true,
    menuActions: CardMenuActions? = null
) {
    val images = remember(card.attachments, showImages) {
        if (showImages) AttachmentUtils.getPreviewImages(card.attachments) else emptyList()
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
            CardBackground(card)
            Column {
                if (images.isNotEmpty()) CardImages(card.id, images)
                CardBody(card, isCompact, menuActions)
            }
        }
    }
}

/** What there is behind the text: a bit of depth and, if the user has given the card a color, a tint and a strip. */
@Composable
private fun BoxScope.CardBackground(card: Card) {
    if (!card.isDone && !card.archived) {
        val shade = MaterialTheme.colorScheme.primary.copy(alpha = 0.02f)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(colors = listOf(Color.Transparent, shade)),
                    shape = RoundedCornerShape(16.dp)
                )
        )
    }

    val color = remember(card.color) {
        card.color?.takeIf { it.isNotBlank() }?.let { ColorUtils.parseColorString(it) }
    } ?: return
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(color = color.copy(alpha = CARD_COLOR_TINT_ALPHA), shape = RoundedCornerShape(16.dp))
    )
    Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
        Box(modifier = Modifier.fillMaxHeight().width(CardColorStripWidth).background(color))
    }
}

@Composable
private fun CardImages(cardId: Int, images: List<Attachment>) {
    val session = LocalDeckSession.current
    // The more there are, the narrower each one is.
    val imageWidth = when (images.size) {
        1 -> 1024
        2 -> 512
        else -> 340
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        images.forEach { image ->
            AuthenticatedAsyncImage(
                url = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl = session.serverUrl,
                    cardId = cardId,
                    attachment = image,
                    width = imageWidth,
                    height = 0 // Request width-based scaling to preserve aspect ratio (avoid server crop)
                ),
                contentDescription = stringResource(R.string.deck_card_attachment),
                authToken = session.authHeader,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                // The background is what is seen while it loads: no spinner is needed.
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                showLoadingIndicator = false,
                showErrorIcon = false
            )
        }
    }
}

@Composable
private fun CardBody(card: Card, isCompact: Boolean, menuActions: CardMenuActions?) {
    val me = LocalDeckSession.current.userId
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isCompact) 10.dp else 14.dp,
                vertical = if (isCompact) 10.dp else 12.dp
            )
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            CardTitle(card, isCompact, modifier = Modifier.weight(1f))
            if (isCompact) card.duedate?.let { CompactDueDate(it, isDone = card.isDone) }
            menuActions?.let { actions ->
                CardOptionsMenu(
                    card = card,
                    isAssignedToMe = card.assignedUsers.orEmpty().any { it.participant.uid == me },
                    actions = actions
                )
            }
        }

        if (card.archived) {
            Spacer(modifier = Modifier.height(6.dp))
            ArchivedMark()
        }
        if (card.hasIndicators) {
            Spacer(modifier = Modifier.height(if (isCompact) 6.dp else 10.dp))
            CardIndicators(card, isCompact)
        }
    }
}

/**
 * If the title is only a URL and the server has resolved the link, it is the title of the page, as on the web. What the
 * user edits is still the real one; this is only what is drawn.
 */
@Composable
private fun CardTitle(card: Card, isCompact: Boolean, modifier: Modifier = Modifier) {
    // In compact mode the button does not fit.
    val link = if (isCompact) null else cardLinkOf(card)

    // The 🔗 goes INSIDE the text, and it is a button. A separate icon next to the ⋯ would reserve its width
    // for the **whole title height**. Inline it reserves nothing: it flows with the text and grows with the
    // font.
    //
    // The price is the touch area: an inline gap cannot exceed the line height, so it is about 24dp instead
    // of the recommended 48dp. Missing the tap opens the card details, which is harmless.
    val text = buildAnnotatedString {
        if (link != null) {
            appendInlineContent(LINK_ICON_ID, "\uD83D\uDD17")
            // Non-breaking space: with a normal one, a title of a single long word would drop whole to the
            // next line and leave the mark alone above.
            append('\u00A0')
        }
        append(displayTitleOf(card))
    }

    Text(
        text = text,
        inlineContent = if (link == null) emptyMap() else mapOf(LINK_ICON_ID to linkButton(link)),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (card.archived) 0.6f else 1f),
        // Truncated: the title of a link card becomes the page title, which can be very long and eat the
        // whole column. The full title is in the details.
        maxLines = if (isCompact) 1 else TITLE_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 20.sp,
        modifier = modifier
    )
}

/**
 * Tonal circle: it says "this is tappable". The web draws it flat because on desktop the hover already says so, and on
 * mobile there is no hover.
 *
 * `openUrl` (core/common) and not `uriHandler.openUri`: the URL comes from a card anyone may have written, and the
 * http/https allowlist lives there.
 */
private fun linkButton(link: String) = InlineTextContent(
    Placeholder(
        width = LINK_CHIP_SIZE,
        height = LINK_CHIP_SIZE,
        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
    )
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable { openUrl(link) },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = stringResource(R.string.deck_open_link),
            modifier = Modifier.fillMaxSize(0.62f),
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

/** Only the icon, next to the title. */
@Composable
private fun CompactDueDate(duedate: String, isDone: Boolean) {
    Icon(
        imageVector = dueDateIcon(duedate),
        contentDescription = stringResource(R.string.deck_due_date),
        modifier = Modifier
            .size(20.dp)
            .padding(end = 6.dp),
        tint = if (isDone) DoneColor else remember(duedate) { DateColors.getDateColors(duedate).second }
    )
}

@Composable
private fun ArchivedMark() {
    val color = Color(0xFFFF9800)
    Surface(shape = RoundedCornerShape(4.dp), color = color.copy(alpha = 0.15f)) {
        Text(
            text = stringResource(R.string.deck_card_archived),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private class CardStates : PreviewParameterProvider<Card> {
    override val values = DeckPreviewData.cards.asSequence()
}

@ThemePreviews
@Composable
private fun CardItemPreview(@PreviewParameter(CardStates::class) card: Card) {
    AppTheme { CardItem(card, onClick = {}, modifier = Modifier.padding(16.dp), menuActions = NoCardMenuActions) }
}

@ThemePreviews
@Composable
private fun CardItemCompactPreview(@PreviewParameter(CardStates::class) card: Card) {
    AppTheme { CardItem(card, onClick = {}, modifier = Modifier.padding(16.dp), isCompact = true) }
}
