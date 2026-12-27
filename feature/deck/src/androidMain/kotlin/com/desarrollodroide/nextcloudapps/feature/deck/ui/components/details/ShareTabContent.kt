package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.UserAvatar
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.canShareBoard
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.io.Serializable

/** Who can be added to a board, as their name is typed. */
data class PeopleSearch(val results: List<User> = emptyList(), val isSearching: Boolean = false)

/** What can be done with the people of a board. */
data class BoardShareActions(
    val onShare: (User) -> Unit,
    val onRemove: (AclRule) -> Unit,
    /** The same rule with its new permissions. */
    val onUpdatePermissions: (AclRule) -> Unit,
    /** Only the owner can give the board away. */
    val onTransfer: (AclRule) -> Unit,
    val onSearch: (String) -> Unit,
    val onClearSearch: () -> Unit
)

/** What is open over the people of the board. It is saved when the Activity is recreated, so they go by their id. */
private sealed interface ShareDialog : Serializable {
    data object AddPerson : ShareDialog
    data class Permissions(val aclId: Int) : ShareDialog
    data class Transfer(val aclId: Int) : ShareDialog
}

/**
 * Who is on a board and what each one can do.
 *
 * @param isOwner the board is mine.
 * @param lastActionFailed the last change was rejected: the permissions stop waiting for it.
 */
@Composable
fun ShareTabContent(
    board: Board,
    search: PeopleSearch,
    isOwner: Boolean,
    lastActionFailed: Boolean,
    actions: BoardShareActions
) {
    val canShare = board.permissions.canShareBoard
    var dialog by rememberSaveable { mutableStateOf<ShareDialog?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { Introduction(canShare, onAdd = { dialog = ShareDialog.AddPerson }) }
        item { OwnerItem(board.owner) }
        if (board.acl.isEmpty()) {
            item { NobodyElse() }
        } else {
            items(items = board.acl, key = { it.id }) { acl ->
                SharedPersonItem(
                    acl = acl,
                    onEditChange = { canEdit: Boolean ->
                        actions.onUpdatePermissions(acl.copy(permissionEdit = canEdit))
                    }.takeIf { canShare },
                    onMore = { dialog = ShareDialog.Permissions(acl.id) }.takeIf { board.permissions.manage },
                    modifier = Modifier.animateItem()
                )
            }
        }
        item { RelatedResources() }
    }

    val onDismiss = { dialog = null }
    when (val open = dialog) {
        null -> Unit
        ShareDialog.AddPerson -> AddPersonSheet(board, search, actions, onDismiss)
        is ShareDialog.Permissions -> board.acl.find { it.id == open.aclId }?.let { acl ->
            PersonPermissionsSheet(
                acl = acl,
                lastActionFailed = lastActionFailed,
                onUpdate = actions.onUpdatePermissions,
                onTransfer = { dialog = ShareDialog.Transfer(acl.id) }.takeIf { isOwner && !acl.isGroup },
                onRemove = {
                    onDismiss()
                    actions.onRemove(acl)
                },
                onDismiss = onDismiss
            )
        }
        is ShareDialog.Transfer -> board.acl.find { it.id == open.aclId }?.let { acl ->
            TransferDialog(
                name = acl.name,
                onDismiss = onDismiss,
                onConfirm = {
                    onDismiss()
                    actions.onTransfer(acl)
                }
            )
        }
    }
}

internal val AclRule.name: String get() = participant.displayname ?: participant.uid

@Composable
private fun Introduction(canShare: Boolean, onAdd: () -> Unit) {
    Column {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.deck_share_board_with_a_user_group_or_team),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        if (canShare) AddButton(Icons.Outlined.PersonAdd, stringResource(R.string.deck_add_user), onAdd)
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun NobodyElse() {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.deck_no_shared_users_yet),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RelatedResources() {
    Column {
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.deck_related_resources),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            modifier = Modifier.padding(vertical = 8.dp).semantics { heading() }
        )
        Text(
            text = stringResource(R.string.deck_anything_shared_with_the_same_group_of),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun PersonCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun OwnerItem(owner: Owner) {
    PersonCard {
        UserAvatar(owner.uid, owner.displayname, size = 48.dp, fontSize = 20.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = owner.displayname ?: owner.uid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = stringResource(R.string.deck_board_owner),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * @param onEditChange null if I cannot change what others can do.
 * @param onMore the rest of its permissions. Null without `manage`, and then there is no button.
 */
@Composable
private fun SharedPersonItem(
    acl: AclRule,
    onEditChange: ((Boolean) -> Unit)?,
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    PersonCard(modifier) {
        PersonOrGroupAvatar(acl, size = 48.dp, fontSize = 20.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = if (acl.isGroup) stringResource(R.string.deck_group_named, acl.name) else acl.name,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(8.dp))
        CanEditCheckbox(isChecked = acl.permissionEdit, onChange = onEditChange)
        if (onMore != null) {
            IconButton(onClick = onMore) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(UiR.string.common_more_options)
                )
            }
        }
    }
}

@Composable
private fun CanEditCheckbox(isChecked: Boolean, onChange: ((Boolean) -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            // With its text: on its own the box is read without a name.
            .toggleable(
                value = isChecked,
                enabled = onChange != null,
                role = Role.Checkbox,
                onValueChange = { onChange?.invoke(it) }
            )
            .padding(horizontal = 4.dp)
    ) {
        Checkbox(
            checked = isChecked,
            enabled = onChange != null,
            onCheckedChange = null,
            // The room that it has by itself when it can be tapped.
            modifier = Modifier.minimumInteractiveComponentSize()
        )
        Text(
            text = stringResource(UiR.string.common_can_edit),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun PersonOrGroupAvatar(acl: AclRule, size: Dp, fontSize: TextUnit) {
    if (!acl.isGroup) {
        UserAvatar(acl.participant.uid, acl.participant.displayname, size, fontSize)
        return
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Group,
            contentDescription = null,
            modifier = Modifier.size(size / 2),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TransferDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deck_transfer_the_board)) },
        text = { Text(stringResource(R.string.deck_are_you_sure_you_want_to_transfer_the_board, name)) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.deck_transfer)) }
        }
    )
}

/** For the previews of whatever has the people of a board. */
internal val NoBoardShareActions = BoardShareActions(
    onShare = {},
    onRemove = {},
    onUpdatePermissions = {},
    onTransfer = {},
    onSearch = {},
    onClearSearch = {}
)

@Composable
private fun TabPreview(board: Board) {
    AppTheme {
        ShareTabContent(
            board = board,
            search = PeopleSearch(),
            isOwner = true,
            lastActionFailed = false,
            actions = NoBoardShareActions
        )
    }
}

@ThemePreviews
@Composable
private fun ShareTabPreview() {
    val board = DeckPreviewData.sampleBoard
    TabPreview(board.copy(permissions = board.permissions.copy(manage = true)))
}

@ThemePreviews
@Composable
private fun ShareTabReadOnlyPreview() = TabPreview(DeckPreviewData.sampleBoard.copy(acl = emptyList()))
