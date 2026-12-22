package com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun MoveCopyCardDialog(
    currentBoardId: Int,
    availableBoards: List<Board>,
    onDismiss: () -> Unit,
    onMoveCard: (targetBoardId: Int, targetStackId: Int) -> Unit,
    onCopyCard: (targetBoardId: Int, targetStackId: Int) -> Unit,
    onLoadBoardStacks: suspend (boardId: Int) -> List<Stack>
) {
    var selectedBoard by remember { mutableStateOf<Board?>(null) }

    // Pre-select current board when availableBoards loads
    LaunchedEffect(availableBoards) {
        if (selectedBoard == null && availableBoards.isNotEmpty()) {
            selectedBoard = availableBoards.find { it.id == currentBoardId }
        }
    }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var availableStacks by remember { mutableStateOf<List<Stack>>(emptyList()) }
    var expandedBoardDropdown by remember { mutableStateOf(false) }
    var expandedStackDropdown by remember { mutableStateOf(false) }

    // Track the anchor widths so each DropdownMenu matches its parent (OutlinedCard).
    // Plain DropdownMenu renders in its own Popup window, so fillMaxWidth(...) measures
    // against the full window, not the anchor — the menu spills outside the dialog.
    val density = LocalDensity.current
    var boardAnchorWidthPx by remember { mutableIntStateOf(0) }
    var stackAnchorWidthPx by remember { mutableIntStateOf(0) }

    // Measure the *actual* height of the first DropdownMenuItem so we can compute the
    // menu's max height in a way that survives system font scale, density, item padding
    // changes, screen size, etc. Fallback (48dp) is Material 3 default — used only for
    // the first frame before the first measurement lands.
    var boardItemHeightDp by remember { mutableStateOf(48.dp) }
    var stackItemHeightDp by remember { mutableStateOf(48.dp) }
    // When the list overflows MAX_VISIBLE_ITEMS, show MAX + a partial-item peek to signal
    // scrollability. Otherwise let the menu wrap to content height (no max).
    val maxVisibleDropdownItems = 5
    val dropdownPeekRatio = 0.75f
    // DropdownMenu adds 8dp internal vertical padding top + bottom. Compensate so the
    // peek is actually visible (otherwise the padding eats it).
    val dropdownVerticalPadding = 16.dp
    // Container color captured once so the bottom fade can blend to the *exact* same
    // color as the menu background — no visible seam.
    val menuContainerColor = MaterialTheme.colorScheme.surfaceContainer
    // Bottom haze: fades the lower part of the peeked item, signaling "more below".
    val dropdownFadeHeight = 56.dp

    // Load stacks when board is selected (including initial load for current board)
    LaunchedEffect(selectedBoard) {
        // The lists of the previous board cannot be chosen while the new ones arrive.
        selectedStack = null
        availableStacks = emptyList()
        selectedBoard?.let { board -> availableStacks = onLoadBoardStacks(board.id) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 8.dp
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.deck_move_copy_card),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(UiR.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Board selection dropdown
                Text(
                    text = stringResource(R.string.deck_select_a_board),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { boardAnchorWidthPx = it.width }
                ) {
                    val boardDropdownText = stringResource(R.string.deck_board_dropdown)
                    OutlinedCard(
                        onClick = { expandedBoardDropdown = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = boardDropdownText },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedBoard?.title ?: stringResource(R.string.deck_select_a_board),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedBoard != null) {
                                    IconButton(
                                        onClick = {
                                            selectedBoard = null
                                            selectedStack = null
                                            availableStacks = emptyList()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.deck_clear_selection),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = stringResource(R.string.deck_dropdown),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val boardOverflows = availableBoards.size > maxVisibleDropdownItems
                    DropdownMenu(
                        expanded = expandedBoardDropdown,
                        onDismissRequest = { expandedBoardDropdown = false },
                        // Rounded corners so the menu doesn't look like a square "system"
                        // popup, but subtle enough not to clip the peeked item at the bottom.
                        shape = RoundedCornerShape(12.dp),
                        containerColor = menuContainerColor,
                        modifier = Modifier
                            .width(with(density) { boardAnchorWidthPx.toDp() })
                            .heightIn(
                                max = if (boardOverflows) {
                                    boardItemHeightDp * (maxVisibleDropdownItems + dropdownPeekRatio) +
                                        dropdownVerticalPadding
                                } else {
                                    Dp.Unspecified
                                }
                            )
                            .drawWithContent {
                                drawContent()
                                if (boardOverflows) {
                                    val fadePx = dropdownFadeHeight.toPx()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, menuContainerColor),
                                            startY = size.height - fadePx,
                                            endY = size.height
                                        )
                                    )
                                }
                            }
                    ) {
                        availableBoards.forEachIndexed { index, board ->
                            DropdownMenuItem(
                                modifier = if (index == 0) {
                                    Modifier.onSizeChanged {
                                        boardItemHeightDp = with(density) { it.height.toDp() }
                                    }
                                } else {
                                    Modifier
                                },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        // Board color indicator
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    color = ColorUtils.parseColorString(board.color)
                                                )
                                        )
                                        
                                        Spacer(modifier = Modifier.width(12.dp))
                                        
                                        Text(
                                            text = board.title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                },
                                onClick = {
                                    selectedBoard = board
                                    expandedBoardDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Stack selection dropdown
                Text(
                    text = stringResource(R.string.deck_select_a_list),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { stackAnchorWidthPx = it.width }
                ) {
                    val stackDropdownText = stringResource(R.string.deck_stack_dropdown)
                    OutlinedCard(
                        onClick = {
                            if (selectedBoard != null) {
                                expandedStackDropdown = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = stackDropdownText },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (selectedBoard != null) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedStack?.title ?: stringResource(R.string.deck_select_a_list),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selectedBoard != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                            
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = stringResource(R.string.deck_dropdown),
                                tint = if (selectedBoard != null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                        }
                    }

                    val stackOverflows = availableStacks.size > maxVisibleDropdownItems
                    DropdownMenu(
                        expanded = expandedStackDropdown,
                        onDismissRequest = { expandedStackDropdown = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = menuContainerColor,
                        modifier = Modifier
                            .width(with(density) { stackAnchorWidthPx.toDp() })
                            .heightIn(
                                max = if (stackOverflows) {
                                    stackItemHeightDp * (maxVisibleDropdownItems + dropdownPeekRatio) +
                                        dropdownVerticalPadding
                                } else {
                                    Dp.Unspecified
                                }
                            )
                            .drawWithContent {
                                drawContent()
                                if (stackOverflows) {
                                    val fadePx = dropdownFadeHeight.toPx()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, menuContainerColor),
                                            startY = size.height - fadePx,
                                            endY = size.height
                                        )
                                    )
                                }
                            }
                    ) {
                        availableStacks.forEachIndexed { index, stack ->
                            DropdownMenuItem(
                                modifier = if (index == 0) {
                                    Modifier.onSizeChanged {
                                        stackItemHeightDp = with(density) { it.height.toDp() }
                                    }
                                } else {
                                    Modifier
                                },
                                text = {
                                    Column {
                                        Text(
                                            text = stack.title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        if (stack.cards.isNotEmpty()) {
                                            Text(
                                                text = pluralStringResource(
                                                    R.plurals.deck_cards,
                                                    stack.cards.size,
                                                    stack.cards.size
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    selectedStack = stack
                                    expandedStackDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Move button
                    OutlinedButton(
                        onClick = {
                            selectedBoard?.let { board ->
                                selectedStack?.let { stack ->
                                    onMoveCard(board.id, stack.id)
                                    onDismiss()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = selectedBoard != null && selectedStack != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.deck_move_card),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    // Copy button
                    OutlinedButton(
                        onClick = {
                            selectedBoard?.let { board ->
                                selectedStack?.let { stack ->
                                    onCopyCard(board.id, stack.id)
                                    onDismiss()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = selectedBoard != null && selectedStack != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.deck_copy_card),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
