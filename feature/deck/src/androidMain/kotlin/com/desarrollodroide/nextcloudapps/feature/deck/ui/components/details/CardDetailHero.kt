package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.previewCard
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The header of a card's detail screen. The title comes first: it takes several lines if needed, and below it go the
 * labels.
 *
 * The header is neutral; [Card.color], the colour the user gives the card (it also colours its row on the board), is
 * shown as a small accent shape next to the title.
 */
@Composable
fun CardDetailHero(state: CardDetailsState, onTitleChange: (String) -> Unit, onBackClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
                // The header is NEUTRAL. Tinting the whole surface with the card colour looks muddy over such a large
                // area, and the text contrast would change with whichever hex was picked.
                .background(MaterialTheme.colorScheme.surfaceContainer)
                // The inset goes INSIDE the background, not outside: this way the background reaches the very top and
                // the status bar sits over it. Outside, a strip of the screen background would show above it, and
                // without it the back arrow would end up under the clock.
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(bottom = 22.dp),
        ) {
            IconButton(onClick = onBackClick, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(UiR.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                state.boardTitle?.let { Breadcrumb(boardTitle = it, stackTitle = state.stackTitle) }
                Row(verticalAlignment = Alignment.Top) {
                    state.card.color?.takeIf { it.isNotBlank() }?.let { CardColorMark(it) }
                    TitleField(savedTitle = state.card.title, isReadOnly = !state.isEditable, onChange = onTitleChange)
                }
                val labels = state.card.labels.orEmpty()
                if (labels.isNotEmpty()) FirstLabels(labels)
            }
        }
        // The bar is OVERLAID on the bottom edge of the header, not in the flow, where it would push everything down
        // when it appears and back when it vanishes: a layout jump on every save is worse than no indicator.
        SavingBar(isVisible = state.isSaving, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * "Board › List". On a tablet both panes are visible and the board is right there, but the list is NOT: the card does
 * not say which one it comes from unless it is drawn here.
 */
@Composable
private fun Breadcrumb(boardTitle: String, stackTitle: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        BreadcrumbText(boardTitle)
        if (stackTitle != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BreadcrumbText(stackTitle)
        }
    }
}

@Composable
private fun BreadcrumbText(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun CardColorMark(color: String) {
    Box(
        modifier = Modifier
            .padding(top = 6.dp, end = 14.dp)
            .size(22.dp)
            .clip(ExpressiveShape.Clover.asShape())
            .background(ColorUtils.parseColorString(color))
    )
}

/** The title, which is changed in place. */
@Composable
private fun TitleField(savedTitle: String, isReadOnly: Boolean, onChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    // While it is being typed, the field does not take what arrives from outside: the title is saved trimmed, and
    // its own echo would eat the space just typed.
    var title by rememberSaveable { mutableStateOf(savedTitle) }
    var isTyping by remember { mutableStateOf(false) }
    LaunchedEffect(savedTitle) { if (!isTyping) title = savedTitle }

    BasicTextField(
        value = title,
        onValueChange = { typed ->
            if (!isReadOnly) {
                // The field is multi-line so a long title shows whole, but Enter is not part of the title: it ends
                // editing.
                if (typed.hasLineBreak()) focusManager.clearFocus()
                title = typed.onOneLine()
                onChange(title)
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        readOnly = isReadOnly,
        textStyle = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focus ->
                isTyping = focus.isFocused
                // An empty title is never saved: the card keeps the one it had.
                if (!focus.isFocused && title.isBlank()) title = savedTitle
            },
    )
}

private val lineBreaks = Regex("[\\r\\n]+")

private fun String.hasLineBreak(): Boolean = any { it == '\n' || it == '\r' }

/** The Enter at the end is only the end of the typing. The line breaks of a pasted text become spaces. */
private fun String.onOneLine(): String =
    if (hasLineBreak()) trimEnd('\r', '\n').replace(lineBreaks, " ") else this

/**
 * Only the first ones: the header is not the place to manage them (that is the Details tab) but to recognise the card
 * at a glance.
 */
@Composable
private fun FirstLabels(labels: List<Label>, max: Int = 3) {
    Row(modifier = Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.take(max).forEach { label ->
            val color = ColorUtils.parseColorString(label.color)
            Text(
                text = label.title,
                style = MaterialTheme.typography.labelLarge,
                color = ColorUtils.contentColorOn(color),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(color)
                    .padding(horizontal = 13.dp, vertical = 5.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (labels.size > max) {
            Text(
                text = "+${labels.size - max}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 5.dp),
            )
        }
    }
}

/**
 * A write to the server is in flight. Every change (a label, a date, the colour) takes as long as the network takes:
 * without feedback, a tap that does nothing visible for seconds is indistinguishable from a hang.
 */
@Composable
private fun SavingBar(isVisible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = isVisible,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(50)),
        )
    }
}

@ThemePreviews
@Composable
private fun CardDetailHeroPreview() {
    val card = DeckPreviewData.sampleCardChecklist.copy(labels = DeckPreviewData.sampleBoard.labels)
    AppTheme { CardDetailHero(previewCard.copy(card = card, isSaving = true), onTitleChange = {}, onBackClick = {}) }
}
