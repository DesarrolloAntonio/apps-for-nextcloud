package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * What somebody, or a group, can do with the board, and how to take them off it.
 *
 * @param lastActionFailed the last change was rejected: the box that was waiting for it is there again.
 * @param onTransfer null if the board cannot be given to them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PersonPermissionsSheet(
    acl: AclRule,
    lastActionFailed: Boolean,
    onUpdate: (AclRule) -> Unit,
    onTransfer: (() -> Unit)?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        PersonPermissionsContent(acl, lastActionFailed, onUpdate, onTransfer, onRemove)
    }
}

@Composable
private fun PersonPermissionsContent(
    acl: AclRule,
    lastActionFailed: Boolean,
    onUpdate: (AclRule) -> Unit,
    onTransfer: (() -> Unit)?,
    onRemove: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
        Header(acl)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            shape = MaterialTheme.shapes.large
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                PermissionRow(
                    title = stringResource(UiR.string.common_can_share),
                    text = stringResource(R.string.deck_allow_sharing_board_with_others),
                    isGranted = acl.permissionShare,
                    lastActionFailed = lastActionFailed,
                    onChange = { onUpdate(acl.copy(permissionShare = it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                PermissionRow(
                    title = stringResource(R.string.deck_can_manage),
                    text = stringResource(R.string.deck_full_access_to_board_settings),
                    isGranted = acl.permissionManage,
                    lastActionFailed = lastActionFailed,
                    onChange = { onUpdate(acl.copy(permissionManage = it)) }
                )
            }
        }
        if (onTransfer != null) {
            Spacer(modifier = Modifier.height(16.dp))
            ActionCard(
                icon = Icons.Outlined.AccountCircle,
                title = stringResource(R.string.deck_transfer_ownership),
                text = stringResource(R.string.deck_make_this_user_the_board_owner),
                color = MaterialTheme.colorScheme.primary,
                container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                hasArrow = true,
                onClick = onTransfer
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        ActionCard(
            icon = Icons.Outlined.Delete,
            title = stringResource(R.string.deck_remove_user),
            text = stringResource(R.string.deck_revoke_all_access_to_this_board),
            color = MaterialTheme.colorScheme.error,
            container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
            hasArrow = false,
            onClick = onRemove
        )
    }
}

@Composable
private fun Header(acl: AclRule) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PersonOrGroupAvatar(acl, size = 56.dp, fontSize = 24.sp)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = acl.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(
                    if (acl.isGroup) R.string.deck_group_permissions else R.string.deck_user_permissions
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** While the change is on its way there is a wheel instead of the box, which still has the old value. */
@Composable
private fun PermissionRow(
    title: String,
    text: String,
    isGranted: Boolean,
    lastActionFailed: Boolean,
    onChange: (Boolean) -> Unit
) {
    var isChanging by remember { mutableStateOf(false) }
    LaunchedEffect(isGranted, lastActionFailed) { isChanging = false }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = isGranted,
                enabled = !isChanging,
                role = Role.Checkbox,
                onValueChange = {
                    isChanging = true
                    onChange(it)
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (isChanging) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Checkbox(checked = isGranted, onCheckedChange = null)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActionCard(
    icon: ImageVector,
    title: String,
    text: String,
    color: Color,
    container: Color,
    hasArrow: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        shape = MaterialTheme.shapes.large,
        onClick = onClick
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = color
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasArrow) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ContentPreview(acl: AclRule, canTransfer: Boolean) {
    AppTheme {
        Surface {
            PersonPermissionsContent(
                acl = acl,
                lastActionFailed = false,
                onUpdate = {},
                onTransfer = {}.takeIf { canTransfer },
                onRemove = {}
            )
        }
    }
}

@ThemePreviews
@Composable
private fun PersonPermissionsPreview() = ContentPreview(DeckPreviewData.sampleAclUser, canTransfer = true)

@ThemePreviews
@Composable
private fun GroupPermissionsPreview() = ContentPreview(DeckPreviewData.sampleAclGroup, canTransfer = false)
