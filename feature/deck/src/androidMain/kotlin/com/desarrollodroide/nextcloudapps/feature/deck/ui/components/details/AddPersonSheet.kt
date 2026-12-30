package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.UserAvatar
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Board
import kotlinx.coroutines.delay

/** Looks for somebody by their name and adds them to the [board]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddPersonSheet(board: Board, search: PeopleSearch, actions: BoardShareActions, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    // Not at each letter: only after a pause in the typing.
    LaunchedEffect(text) {
        if (text.isNotEmpty()) {
            delay(300)
            actions.onSearch(text)
        }
    }
    val close = {
        onDismiss()
        actions.onClearSearch()
    }

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        AddPersonContent(
            text = text,
            onTextChange = { text = it },
            people = remember(search.results, board) { search.results.notOn(board) },
            isSearching = search.isSearching,
            onAdd = {
                actions.onShare(it)
                close()
            }
        )
    }
}

/** The ones that can still be added. Each one with what it is, because a group may be called like somebody. */
internal fun List<User>.notOn(board: Board): List<User> {
    val alreadyOnIt = board.acl.map { it.participant.uid to it.isGroup }.toSet() + (board.owner.uid to false)
    return filter { (it.username to it.isGroup) !in alreadyOnIt }
}

@Composable
private fun AddPersonContent(
    text: String,
    onTextChange: (String) -> Unit,
    people: List<User>,
    isSearching: Boolean,
    onAdd: (User) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
    ) {
        Text(
            text = stringResource(R.string.deck_add_user),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp).semantics { heading() }
        )
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            placeholder = { Text(stringResource(R.string.deck_search_by_name_or_email)) },
            trailingIcon = { if (isSearching) SmallSpinner() },
            singleLine = true
        )
        when {
            text.isEmpty() -> Hint(stringResource(R.string.deck_start_typing_to_search_users), hasIcon = true)
            people.isEmpty() && !isSearching -> Hint(stringResource(R.string.deck_no_users_found), hasIcon = false)
            else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(people) { person -> FoundPerson(person, isSearching, onClick = { onAdd(person) }) }
            }
        }
    }
}

@Composable
private fun SmallSpinner() {
    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
}

@Composable
private fun Hint(text: String, hasIcon: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasIcon) {
            Icon(
                imageVector = Icons.Outlined.PersonAdd,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FoundPerson(person: User, isSearching: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(person.username, person.displayName, size = 40.dp, fontSize = 16.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = person.displayName, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                val subtitle = if (person.isGroup) stringResource(R.string.deck_group) else person.email
                if (subtitle != null) {
                    Text(text = subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (isSearching) {
                SmallSpinner()
            } else {
                Icon(
                    imageVector = Icons.Outlined.PersonAdd,
                    contentDescription = stringResource(R.string.deck_add_user),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun ContentPreview(text: String, people: List<User> = emptyList()) {
    AppTheme { Surface { AddPersonContent(text, onTextChange = {}, people, isSearching = false, onAdd = {}) } }
}

@ThemePreviews
@Composable
private fun AddPersonPreview() = ContentPreview("a", DeckPreviewData.people)

@ThemePreviews
@Composable
private fun AddPersonNotFoundPreview() = ContentPreview("xyz")

@ThemePreviews
@Composable
private fun AddPersonNothingTypedPreview() = ContentPreview("")
