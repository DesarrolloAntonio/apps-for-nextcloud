package com.desarrollodroide.nextcloudapps.feature.deck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import org.koin.compose.koinInject

/** Whose session is open: to ask the server for its images, and to know which cards and comments are mine. */
@Immutable
data class DeckSession(
    val serverUrl: String = "",
    val authHeader: String = "",
    val userId: String = ""
)

internal fun SessionInfo?.toDeckSession() = DeckSession(
    serverUrl = this?.baseUrl.orEmpty(),
    authHeader = this?.authHeader.orEmpty(),
    userId = this?.uid.orEmpty()
)

/** Only the innermost pieces need it, so it does not go through all the ones around them. Empty in the previews. */
val LocalDeckSession = staticCompositionLocalOf { DeckSession() }

@Composable
fun ProvideDeckSession(content: @Composable () -> Unit) {
    val sessionUseCase: SessionUseCase = koinInject()
    val account by sessionUseCase.sessionState.collectAsStateWithLifecycle()
    val session = remember(account) { sessionUseCase.currentSessionInfo().toDeckSession() }
    CompositionLocalProvider(LocalDeckSession provides session, content = content)
}
