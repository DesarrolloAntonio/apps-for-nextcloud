package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Chooses a board and one of its lists, to move a card there or to leave a copy.
 *
 * @param currentBoardId the board that starts chosen. Null while it is not known.
 */
@Composable
fun MoveCopyCardDialog(
    currentBoardId: Int?,
    boards: List<Board>,
    loadStacks: suspend (boardId: Int) -> List<Stack>,
    onDismiss: () -> Unit,
    onMove: (boardId: Int, stackId: Int) -> Unit,
    onCopy: (boardId: Int, stackId: Int) -> Unit
) {
    // What is chosen goes by its id, so that turning the device does not undo it.
    var boardId by rememberSaveable(currentBoardId) { mutableStateOf(currentBoardId) }
    var stackId by rememberSaveable { mutableStateOf<Int?>(null) }
    val board = boards.find { it.id == boardId }
    val stacks by produceState(emptyList<Stack>(), board?.id) {
        // The lists of the previous board cannot be chosen while the new ones arrive.
        value = emptyList()
        board?.let { value = loadStacks(it.id) }
    }
    val stack = stacks.find { it.id == stackId }
    val chooseBoard = { id: Int? ->
        boardId = id
        stackId = null
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                Header(onDismiss)
                Spacer(modifier = Modifier.height(20.dp))
                PickerDropdown(
                    label = stringResource(R.string.deck_select_a_board),
                    description = stringResource(R.string.deck_board_dropdown),
                    selected = board?.title,
                    options = boards,
                    onPick = { chooseBoard(it.id) },
                    onClear = { chooseBoard(null) }
                ) { BoardOption(it) }
                Spacer(modifier = Modifier.height(16.dp))
                PickerDropdown(
                    label = stringResource(R.string.deck_select_a_list),
                    description = stringResource(R.string.deck_stack_dropdown),
                    selected = stack?.title,
                    options = stacks,
                    onPick = { stackId = it.id },
                    // There are no lists to choose from without a board.
                    isEnabled = board != null
                ) { StackOption(it) }
                Spacer(modifier = Modifier.height(24.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val confirm = { action: (Int, Int) -> Unit ->
                        if (board != null && stack != null) action(board.id, stack.id)
                    }
                    ActionButton(stringResource(R.string.deck_move_card), stack != null) { confirm(onMove) }
                    ActionButton(stringResource(R.string.deck_copy_card), stack != null) { confirm(onCopy) }
                }
            }
        }
    }
}

@Composable
private fun Header(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.deck_move_copy_card),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(UiR.string.common_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BoardOption(board: Board) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ColorUtils.parseColorString(board.color))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = board.title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun StackOption(stack: Stack) {
    Column {
        Text(text = stack.title, style = MaterialTheme.typography.bodyLarge)
        if (stack.cards.isNotEmpty()) {
            Text(
                text = pluralStringResource(R.plurals.deck_cards, stack.cards.size, stack.cards.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RowScope.ActionButton(text: String, isEnabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.weight(1f),
        enabled = isEnabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
    ) {
        Text(text = text, modifier = Modifier.padding(vertical = 4.dp))
    }
}

/**
 * A field that opens a menu with its [options].
 *
 * @param label over the field, and inside it while nothing has been chosen.
 * @param onClear null if what has been chosen cannot be taken off.
 */
@Composable
private fun <T> PickerDropdown(
    label: String,
    description: String,
    selected: String?,
    options: List<T>,
    onPick: (T) -> Unit,
    onClear: (() -> Unit)? = null,
    isEnabled: Boolean = true,
    option: @Composable (T) -> Unit
) {
    var isOpen by remember { mutableStateOf(false) }
    // The menu is as wide as the field. It has a window of its own, so `fillMaxWidth` would measure it against the
    // whole screen and it would spill outside the dialog.
    var widthPx by remember { mutableIntStateOf(0) }

    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
    Box(modifier = Modifier.fillMaxWidth().onSizeChanged { widthPx = it.width }) {
        PickerField(
            text = selected ?: label,
            description = description,
            isEnabled = isEnabled,
            onClick = { isOpen = true },
            onClear = onClear.takeIf { selected != null }
        )
        PickerMenu(
            isOpen = isOpen,
            width = with(LocalDensity.current) { widthPx.toDp() },
            options = options,
            onDismiss = { isOpen = false },
            onPick = {
                onPick(it)
                isOpen = false
            },
            option = option
        )
    }
}

@Composable
private fun PickerField(
    text: String,
    description: String,
    isEnabled: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)?
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    OutlinedCard(
        onClick = { if (isEnabled) onClick() },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isEnabled) 0.3f else 0.1f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isEnabled) MaterialTheme.colorScheme.onSurface else muted.copy(alpha = 0.5f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onClear != null) {
                    IconButton(onClick = onClear, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.deck_clear_selection),
                            tint = muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = stringResource(R.string.deck_dropdown),
                    tint = if (isEnabled) muted else muted.copy(alpha = 0.5f)
                )
            }
        }
    }
}

/** How many options are seen at once. The next one peeks out under them, to say that there are more. */
private const val MAX_VISIBLE_OPTIONS = 5
private const val PEEK_RATIO = 0.75f

/** The padding that the menu has inside, above and below. Without counting it, it would eat the peek. */
private val MenuPadding = 16.dp

/** The part of the menu that fades out over the option that peeks out. */
private val FadeHeight = 56.dp

@Composable
private fun <T> PickerMenu(
    isOpen: Boolean,
    width: Dp,
    options: List<T>,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
    option: @Composable (T) -> Unit
) {
    val density = LocalDensity.current
    // The real one is measured, because it changes with the size of the font. This one is only for the first frame.
    var optionHeight by remember { mutableStateOf(48.dp) }
    val hasMore = options.size > MAX_VISIBLE_OPTIONS
    // The fade ends in the same color as the background of the menu, so there is no seam.
    val background = MaterialTheme.colorScheme.surfaceContainer

    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onDismiss,
        // Rounded corners so the menu doesn't look like a square "system" popup, but subtle enough not to clip the
        // option that peeks out at the bottom.
        shape = RoundedCornerShape(12.dp),
        containerColor = background,
        modifier = Modifier
            .width(width)
            .heightIn(
                max = if (hasMore) optionHeight * (MAX_VISIBLE_OPTIONS + PEEK_RATIO) + MenuPadding else Dp.Unspecified
            )
            .drawWithContent {
                drawContent()
                if (hasMore) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, background),
                            startY = size.height - FadeHeight.toPx(),
                            endY = size.height
                        )
                    )
                }
            }
    ) {
        options.forEachIndexed { index, item ->
            DropdownMenuItem(
                modifier = if (index == 0) {
                    Modifier.onSizeChanged { optionHeight = with(density) { it.height.toDp() } }
                } else {
                    Modifier
                },
                text = { option(item) },
                onClick = { onPick(item) }
            )
        }
    }
}

@ThemePreviews
@Composable
private fun MoveCopyCardDialogPreview() {
    AppTheme {
        MoveCopyCardDialog(
            currentBoardId = DeckPreviewData.sampleBoard.id,
            boards = listOf(DeckPreviewData.sampleBoard, DeckPreviewData.sampleBoardArchived),
            loadStacks = { DeckPreviewData.stacks },
            onDismiss = {},
            onMove = { _, _ -> },
            onCopy = { _, _ -> }
        )
    }
}
