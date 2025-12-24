package com.desarrollodroide.nextcloudapps.di

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import com.desarrollodroide.nextcloudapps.util.FlowWrapper
import com.desarrollodroide.nextcloudapps.util.asWrapper
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * Helper class to provide Koin dependencies to iOS/Swift code.
 * This class exposes ViewModels and other dependencies needed by SwiftUI.
 *
 * IMPORTANT: ViewModels are cached as lazy properties to ensure the same instance
 * is used across the app. This is critical for state observation to work correctly.
 */
class KoinIOSHelper : KoinComponent {

    // MARK: - Cached ViewModels (lazy to ensure single instance per helper)

    private val loginViewModel: LoginViewModel by lazy { get() }
    private val boardsListViewModel: BoardsListViewModel by lazy { get() }
    private val boardContentViewModel: BoardContentViewModel by lazy { get() }
    private val upcomingCardsViewModel: UpcomingCardsViewModel by lazy { get() }
    private val bookmarksViewModel: BookmarksViewModel by lazy { get() }

    // MARK: - ViewModels (return cached instances)

    fun getLoginViewModel(): LoginViewModel = loginViewModel

    fun getBoardsListViewModel(): BoardsListViewModel = boardsListViewModel

    fun getBoardContentViewModel(): BoardContentViewModel = boardContentViewModel

    fun getUpcomingCardsViewModel(): UpcomingCardsViewModel = upcomingCardsViewModel

    fun getBookmarksViewModel(): BookmarksViewModel = bookmarksViewModel

    // MARK: - Repositories & UseCases (for auth state checking)

    fun getAuthRepository(): AuthRepository = get()

    fun getSessionUseCase(): SessionUseCase = get()

    // MARK: - Flow Wrappers for SwiftUI observation

    /**
     * Get a wrapper for observing BoardsListViewModel's UI state.
     * Usage in Swift:
     * ```swift
     * let wrapper = koinHelper.observeBoardsListUiState()
     * let cancellable = wrapper.watch { state in
     *     // Update UI with state
     * }
     * // Later: cancellable.cancel()
     * ```
     */
    fun observeBoardsListUiState(): FlowWrapper<DeckUiState> {
        return getBoardsListViewModel().uiState.asWrapper()
    }

    /**
     * Get a wrapper for observing pending sync count
     */
    fun observePendingSyncCount(): FlowWrapper<Int> {
        return getBoardsListViewModel().pendingSyncCount.asWrapper()
    }

    // MARK: - Login Flow Wrappers

    /**
     * Get a wrapper for observing LoginViewModel's UI state.
     * States: Empty, Loading, CheckingServer, WaitingForBrowserLogin, Success, Error
     */
    fun observeLoginUiState(): FlowWrapper<LoginUiState> {
        return getLoginViewModel().uiState.asWrapper()
    }

    /**
     * Get a wrapper for observing LoginViewModel's form state.
     * Contains: serverUrl, urlError, isPolling
     */
    fun observeLoginFormState(): FlowWrapper<LoginFormState> {
        return getLoginViewModel().loginFormState.asWrapper()
    }

    // MARK: - Actions

    /**
     * Logout the current user and clear session.
     * This launches a coroutine to handle the suspend call.
     */
    fun logout(onComplete: () -> Unit) {
        MainScope().launch {
            getSessionUseCase().clearPersistedSession()
            onComplete()
        }
    }
}

/**
 * Singleton instance for iOS to access Koin dependencies.
 * Usage in Swift: KoinIOSHelperKt.koinHelper.getLoginViewModel()
 */
val koinHelper = KoinIOSHelper()
