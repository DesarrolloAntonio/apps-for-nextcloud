package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.deck.Card

/**
 * The header of a card's detail screen.
 *
 * It replaces a `TopAppBar` that put the title on one line and cut it mid-word. Here the title
 * comes first: it takes several lines if needed, and below it go the labels, which used to be
 * found only inside the tab.
 *
 * The header is neutral; [Card.color], the colour the user gives the card (it also colours its
 * row on the board), is shown as a small accent shape next to the title.
 *
 * The title is still editable in place: it is a `BasicTextField`, not a `Text`.
 */
@Composable
fun CardDetailHero(
    card: Card,
    onTitleChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * "Board › List". Optional because the detail does not always have those titles at hand:
     * `CardDetailsPaneContent` only receives the `boardId`. When missing, the breadcrumb is not drawn.
     */
    boardTitle: String? = null,
    stackTitle: String? = null,
    readOnly: Boolean = false,
    /**
     * A write to the server is in flight.
     *
     * Every change (a label, a date, the colour) goes to the server and takes as long as the
     * network takes. Without feedback, tapping did nothing visible for seconds, which is
     * indistinguishable from a hang.
     */
    isSaving: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    // While it is being typed, the field does not take what arrives from outside: the title is saved trimmed, and
    // its own echo would eat the space just typed.
    var title by rememberSaveable { mutableStateOf(card.title) }
    var isTyping by remember { mutableStateOf(false) }
    LaunchedEffect(card.title) { if (!isTyping) title = card.title }
    // The header is NEUTRAL. The card colour is shown as an accent (a small shape next to the
    // title), not by tinting the whole surface.
    //
    // Washing the surface with `Card.color` at 22% looks muddy over such a large area: the colour,
    // chosen for a small card, reads neither as the card colour nor as a theme surface, and the
    // text contrast changes with whichever hex was picked. It also matches the board: the colour
    // FILLS a shape, it does not tint a background.
    val background = MaterialTheme.colorScheme.surfaceContainer
    val accent = card.color
        ?.takeIf { it.isNotBlank() }
        ?.let { ColorUtils.parseColorString(it) }

    Box(modifier = modifier.fillMaxWidth()) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
            .background(background)
            // The inset goes INSIDE the background, not outside: this way the background reaches the very
            // top and the status bar sits over it. Outside, a strip of the screen background showed above
            // it. And without it, the back arrow ended up under the clock.
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(bottom = 22.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Box(modifier = Modifier.weight(1f))
            actions()
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (boardTitle != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Text(
                        text = boardTitle.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stackTitle != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stackTitle.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.Top) {
                if (accent != null) {
                    // The accent, with the same clover shape the card has on the board.
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 14.dp)
                            .size(22.dp)
                            .clip(ExpressiveShape.Clover.asShape())
                            .background(accent)
                    )
                }
            // Editable in place, as in the bar it replaces. At this size the title fits whole, which was
            // lost when it was squeezed into one line of the `TopAppBar`.
            BasicTextField(
                value = title,
                // The field is multi-line so a long title shows whole, but Enter is not part of the title:
                // it ends editing. Anything with line breaks (a paste) is kept on one line.
                onValueChange = { newValue ->
                    if (!readOnly) {
                        if (newValue.contains('\n') || newValue.contains('\r')) focusManager.clearFocus()
                        title = newValue.replace(Regex("[\\r\\n]+$"), "").replace(Regex("[\\r\\n]+"), " ")
                        onTitleChange(title)
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                readOnly = readOnly,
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
                        if (!focus.isFocused && title.isBlank()) title = card.title
                    },
            )
            }

            val labels = card.labels.orEmpty()
            if (labels.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Only the first three: the header is not the place to manage them (that is the Details tab)
                    // but to recognise the card at a glance.
                    labels.take(3).forEach { label ->
                        val chip = ColorUtils.parseColorString(label.color)
                        Text(
                            text = label.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColorOn(chip),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(chip)
                                .padding(horizontal = 13.dp, vertical = 5.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (labels.size > 3) {
                        Text(
                            text = "+${labels.size - 3}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }

        // The bar is OVERLAID on the bottom edge of the header, not in the flow: placed between the
        // title and the labels it pushed everything down when it appeared and back when it vanished,
        // and a layout jump on every save is worse than no indicator.
        AnimatedVisibility(
            visible = isSaving,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 10.dp),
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
}

/** Black or white depending on luminance: the colour of a label is chosen by the user. */
private fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF231917) else Color.White
