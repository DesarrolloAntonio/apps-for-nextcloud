package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R

/** What to do with something that changed on the device and on the server at the same time. */
enum class ConflictOption { MINE, SERVER, BOTH }

/**
 * The two versions of something that changed on both sides, one above the other, and the buttons to choose.
 *
 * It **can destroy what the user wrote**: two of the three options throw a version away. That is why it shows both
 * versions, says that it is working (resolving is a network call that can take many seconds, and without a sign of it
 * the button gets pressed again) and asks again before deleting one.
 *
 * @param isResolving the choice is being sent: the buttons give way to a progress indicator.
 * @param error why the last attempt failed, or null.
 * @param canKeepBoth false where there cannot be two copies of the same thing.
 */
@Composable
fun ConflictChoice(
    title: String,
    mine: String,
    server: String,
    isResolving: Boolean,
    onResolve: (ConflictOption) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    canKeepBoth: Boolean = true
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(12.dp))

        VersionPreview(label = stringResource(R.string.common_your_version), body = mine)
        Spacer(Modifier.height(8.dp))
        VersionPreview(label = stringResource(R.string.common_server_version), body = server)

        Spacer(Modifier.height(12.dp))

        if (isResolving) {
            // Without this nothing changes when tapped, and it looks like the button does not work.
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.common_resolving),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            if (error != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            ConflictButtons(onResolve = onResolve, canKeepBoth = canKeepBoth)
        }
    }
}

/**
 * "Keep mine" and "Keep server" **throw a version away for good**, so they ask for confirmation and say what is lost.
 * In the same place: a dialog on top would cover exactly what has to be read. "Keep both", which destroys nothing,
 * stays at one tap.
 */
@Composable
private fun ConflictButtons(onResolve: (ConflictOption) -> Unit, canKeepBoth: Boolean) {
    var pendingConfirmation by remember { mutableStateOf<ConflictOption?>(null) }

    when (val pendingOption = pendingConfirmation) {
        // They wrap: on a phone the three do not fit in a row.
        null -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { pendingConfirmation = ConflictOption.MINE }) {
                Text(stringResource(R.string.common_keep_mine))
            }
            OutlinedButton(onClick = { pendingConfirmation = ConflictOption.SERVER }) {
                Text(stringResource(R.string.common_keep_server))
            }
            // "Keep both" is the non-destructive option, and that is why it is the highlighted one.
            if (canKeepBoth) {
                Button(onClick = { onResolve(ConflictOption.BOTH) }) {
                    Text(stringResource(R.string.common_keep_both))
                }
            }
        }
        else -> Column {
            val keepsMine = pendingOption == ConflictOption.MINE
            Text(
                text = stringResource(
                    if (keepsMine) R.string.common_keeping_yours_deletes_the_server_version
                    else R.string.common_keeping_the_server_version_deletes_yours
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { pendingConfirmation = null; onResolve(pendingOption) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        stringResource(
                            if (keepsMine) R.string.common_delete_server_version else R.string.common_delete_mine
                        )
                    )
                }
                OutlinedButton(onClick = { pendingConfirmation = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    }
}

/** A glimpse of one of the two versions. Trimmed: here you decide, you do not read it whole. */
@Composable
private fun VersionPreview(label: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body.ifBlank { stringResource(R.string.common_empty_body) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ConflictChoicePreview() {
    AppTheme {
        Column(modifier = Modifier.padding(20.dp)) {
            ConflictChoice(
                title = "Shopping list",
                mine = "- Bread\n- Milk\n- Good coffee",
                server = "- Bread\n- Milk\n- Tea",
                isResolving = false,
                onResolve = {}
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            ConflictChoice(
                title = "Meeting",
                mine = "Local",
                server = "Server",
                isResolving = true,
                onResolve = {}
            )
        }
    }
}
