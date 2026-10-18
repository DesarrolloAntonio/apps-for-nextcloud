package com.desarrollodroide.nextcloudapps.di

import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ExportShareDestinationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ImportSharedItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.toJson
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsState
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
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

    // Login y Settings sobreviven a la sesión a propósito: son los que conducen el propio logout
    // y la vuelta a la pantalla de login.
    private val loginViewModel: LoginViewModel by lazy { get() }
    private val settingsViewModel: SettingsViewModel by lazy { get() }

    // IOS-3: los de features NO pueden ser `by lazy`.
    //
    // Este helper es un singleton de proceso y cada VM captura la cuenta en su `init` sin volver a
    // leerla. Con `by lazy` no había forma de tirarlos: cerrar sesión y entrar con otra cuenta del
    // mismo servidor —sin matar la app— dejaba a Bookmarks decidiendo qué carpetas son «mías» y
    // calculando las escrituras contra el usuario ANTERIOR. Ahora se pueden soltar; ver
    // [resetFeatureViewModels], que se llama cuando el logout ha terminado de verdad.
    private var boardsListViewModelRef: BoardsListViewModel? = null
    private var boardContentViewModelRef: BoardContentViewModel? = null
    private var upcomingCardsViewModelRef: UpcomingCardsViewModel? = null
    private var bookmarksViewModelRef: BookmarksViewModel? = null
    private var newsViewModelRef: NewsViewModel? = null
    private var notesViewModelRef: NotesViewModel? = null

    private val boardsListViewModel: BoardsListViewModel
        get() = boardsListViewModelRef ?: get<BoardsListViewModel>().also { boardsListViewModelRef = it }
    private val boardContentViewModel: BoardContentViewModel
        get() = boardContentViewModelRef ?: get<BoardContentViewModel>().also { boardContentViewModelRef = it }
    private val upcomingCardsViewModel: UpcomingCardsViewModel
        get() = upcomingCardsViewModelRef ?: get<UpcomingCardsViewModel>().also { upcomingCardsViewModelRef = it }
    private val bookmarksViewModel: BookmarksViewModel
        get() = bookmarksViewModelRef ?: get<BookmarksViewModel>().also { bookmarksViewModelRef = it }
    private val newsViewModel: NewsViewModel
        get() = newsViewModelRef ?: get<NewsViewModel>().also { newsViewModelRef = it }
    private val notesViewModel: NotesViewModel
        get() = notesViewModelRef ?: get<NotesViewModel>().also { notesViewModelRef = it }

    /**
     * IOS-3: suelta los ViewModels de features para que la siguiente sesión los cree de cero.
     *
     * Se llama desde Swift cuando el logout YA ha terminado (`shouldNavigateToLogin`), no al
     * dispararlo: cancelar por el camino dejaría el logout a medias, que es justo lo que arregló
     * COMMON-7.
     *
     * LÍMITE CONOCIDO: solo se sueltan las referencias. `ViewModel.clear()` —lo único que cancela
     * el `viewModelScope`— es `internal` en androidx.lifecycle, así que desde aquí no hay forma de
     * pararles las corrutinas: los VM viejos siguen observando Room hasta que los recoja el GC.
     * No es grave porque el logout ya ha vaciado esas tablas y nadie mira su estado, pero mientras
     * tanto son trabajo desperdiciado. Cerrarlo del todo pide que los VM expongan su propio
     * `dispose()`, y eso toca los 6 y sus dos plataformas.
     */
    fun resetFeatureViewModels() {
        boardsListViewModelRef = null
        boardContentViewModelRef = null
        upcomingCardsViewModelRef = null
        bookmarksViewModelRef = null
        newsViewModelRef = null
        notesViewModelRef = null
    }

    // MARK: - ViewModels (return cached instances)

    fun getLoginViewModel(): LoginViewModel = loginViewModel

    fun getSettingsViewModel(): SettingsViewModel = settingsViewModel

    fun getBoardsListViewModel(): BoardsListViewModel = boardsListViewModel

    fun getBoardContentViewModel(): BoardContentViewModel = boardContentViewModel

    fun getUpcomingCardsViewModel(): UpcomingCardsViewModel = upcomingCardsViewModel

    fun getBookmarksViewModel(): BookmarksViewModel = bookmarksViewModel

    fun getNewsViewModel(): NewsViewModel = newsViewModel

    fun getNotesViewModel(): NotesViewModel = notesViewModel

    // MARK: - Repositories & UseCases (for auth state checking)

    fun getAuthRepository(): AuthRepository = get()

    fun getSessionUseCase(): SessionUseCase = get()

    /**
     * Sube lo que quedó sin red en los cuatro módulos (ver `SyncAllPendingChangesUseCase`). Lo
     * llama `PendingSyncCoordinator` al volver la app a primer plano y desde la tarea de segundo
     * plano. Devuelve cuántos cambios subió.
     */
    @Throws(Exception::class)
    suspend fun syncAllPendingChanges(): Int = get<SyncAllPendingChangesUseCase>()().synced

    /** Cuántos cambios quedan sin subir, para no programar la tarea de segundo plano en vano. */
    @Throws(Exception::class)
    suspend fun pendingChangesCount(): Int = get<SyncAllPendingChangesUseCase>().pendingCount()

    // MARK: - Share Extension (ver usecase/share/ShareExtensionContract.kt)

    /**
     * Los destinos de la extensión de compartir (tableros, listas, tarjetas, categorías, notas y
     * carpetas) en JSON, sacados de la caché. `null` sin sesión. Lo escribe `ShareExtensionBridge`
     * en el contenedor del App Group.
     */
    @Throws(Exception::class)
    suspend fun exportShareDestinations(): String? = get<ExportShareDestinationsUseCase>()()?.toJson()

    /**
     * Pasa a Room la cola de la extensión (`share-queue.json`). Devuelve los ids que ya se pueden
     * quitar de la cola; lo demás se reintenta la próxima vez.
     */
    @Throws(Exception::class)
    suspend fun importSharedItems(queueJson: String): List<String> = get<ImportSharedItemsUseCase>()(queueJson)

    // MARK: - Network Session (for authenticated image loading)

    private val networkSession: NextcloudNetworkSession by lazy { get() }

    /**
     * Get current session info for authenticated image loading.
     * Returns SessionInfo with baseUrl, username, appPassword, authHeader.
     */
    fun getSessionInfo(): SessionInfo = networkSession.getSessionInfo()

    /**
     * Get the auth header for authenticated requests (e.g., image loading).
     * Returns "Basic <base64>" format.
     */
    fun getAuthHeader(): String = networkSession.getAuthHeader()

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

    /**
     * Get a wrapper for observing pending sync items (for PendingSyncSheet)
     */
    fun observePendingSyncItems(): FlowWrapper<List<PendingSyncOperation>> {
        return getBoardsListViewModel().pendingSyncItems.asWrapper()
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

    /**
     * Get a wrapper for observing LoginViewModel's manual login state.
     * Contains: username, password, rememberSession, usernameError, passwordError
     */
    fun observeManualLoginState(): FlowWrapper<ManualLoginState> {
        return getLoginViewModel().manualLoginState.asWrapper()
    }

    // MARK: - Settings Flow Wrappers

    /**
     * Get a wrapper for observing SettingsViewModel's state.
     * Used to detect logout completion via shouldNavigateToLogin flag.
     */
    fun observeSettingsState(): FlowWrapper<SettingsState> {
        return getSettingsViewModel().state.asWrapper()
    }

    // MARK: - Board Content Flow Wrappers

    /**
     * Get a wrapper for observing BoardContentViewModel's UI state.
     * Contains: board, stacks, cards, filters, loading state
     */
    fun observeBoardContentUiState(): FlowWrapper<BoardUiState> {
        return getBoardContentViewModel().uiState.asWrapper()
    }

    /**
     * Get a wrapper for observing pending sync count for current board
     */
    fun observeBoardContentPendingSyncCount(): FlowWrapper<Int> {
        return getBoardContentViewModel().pendingSyncCount.asWrapper()
    }

    // MARK: - Upcoming Cards Flow Wrappers

    /**
     * Get a wrapper for observing UpcomingCardsViewModel's UI state.
     * Contains: cards grouped by due date categories
     */
    fun observeUpcomingCardsUiState(): FlowWrapper<UpcomingCardsUiState> {
        return getUpcomingCardsViewModel().uiState.asWrapper()
    }

    // MARK: - Bookmarks Flow Wrappers

    /**
     * Get a wrapper for observing BookmarksViewModel's UI state.
     */
    fun observeBookmarksUiState(): FlowWrapper<BookmarksUiState> {
        return getBookmarksViewModel().uiState.asWrapper()
    }

    // MARK: - News Flow Wrappers

    /**
     * Get a wrapper for observing NewsViewModel's UI state.
     * Contains: feeds, folders, items, filters, loading state
     */
    fun observeNewsUiState(): FlowWrapper<NewsUiState> {
        return getNewsViewModel().uiState.asWrapper()
    }

    // MARK: - Notes Flow Wrappers

    /**
     * Get a wrapper for observing NotesViewModel's UI state.
     * Contains: notes, categories, selectedNote, edit state, filters, sort, view mode
     */
    fun observeNotesUiState(): FlowWrapper<NotesUiState> {
        return getNotesViewModel().uiState.asWrapper()
    }

    // MARK: - News Actions (wrapper methods for sealed class actions)

    fun newsRefresh() {
        getNewsViewModel().onAction(NewsUiAction.Refresh)
    }

    fun newsClearError() {
        getNewsViewModel().onAction(NewsUiAction.ClearError)
    }

    fun newsSelectFeed(feed: NewsFeed) {
        getNewsViewModel().onAction(NewsUiAction.SelectFeed(feed))
    }

    fun newsSelectFolder(folder: NewsFolder) {
        getNewsViewModel().onAction(NewsUiAction.SelectFolder(folder))
    }

    fun newsSelectItem(item: NewsItem) {
        getNewsViewModel().onAction(NewsUiAction.SelectItem(item))
    }

    fun newsToggleItemRead(itemId: Long, isCurrentlyRead: Boolean) {
        getNewsViewModel().onAction(NewsUiAction.ToggleItemRead(itemId, isCurrentlyRead))
    }

    fun newsToggleItemStarred(itemId: Long, isCurrentlyStarred: Boolean) {
        getNewsViewModel().onAction(NewsUiAction.ToggleItemStarred(itemId, isCurrentlyStarred))
    }

    fun newsMarkItemsAsReadOnScroll(itemIds: List<Long>) {
        getNewsViewModel().onAction(NewsUiAction.MarkItemsAsReadOnScroll(itemIds))
    }

    fun newsUpdateSearchQuery(query: String) {
        getNewsViewModel().onAction(NewsUiAction.UpdateSearchQuery(query))
    }

    fun newsUpdateFilter(filter: NewsFilter) {
        getNewsViewModel().onAction(NewsUiAction.UpdateFilter(filter))
    }

    fun newsClearSelection() {
        getNewsViewModel().onAction(NewsUiAction.ClearSelection)
    }

    fun newsCreateFeed(url: String, folderId: Long?) {
        getNewsViewModel().onAction(NewsUiAction.CreateFeed(url, folderId))
    }

    fun newsDeleteFeed(feedId: Long) {
        getNewsViewModel().onAction(NewsUiAction.DeleteFeed(feedId))
    }

    fun newsRenameFeed(feedId: Long, newTitle: String) {
        getNewsViewModel().onAction(NewsUiAction.RenameFeed(feedId, newTitle))
    }

    /** `folderId = null` saca el feed a la raíz. */
    fun newsMoveFeed(feedId: Long, folderId: Long?) {
        getNewsViewModel().onAction(NewsUiAction.MoveFeed(feedId, folderId))
    }

    fun newsCreateFolder(name: String) {
        getNewsViewModel().onAction(NewsUiAction.CreateFolder(name))
    }

    fun newsDeleteFolder(folderId: Long) {
        getNewsViewModel().onAction(NewsUiAction.DeleteFolder(folderId))
    }

    fun newsRenameFolder(folderId: Long, newName: String) {
        getNewsViewModel().onAction(NewsUiAction.RenameFolder(folderId, newName))
    }

    fun newsMarkAllRead(newestItemId: Long) {
        getNewsViewModel().onAction(NewsUiAction.MarkAllRead(newestItemId))
    }

    fun newsMarkFeedRead(feedId: Long, newestItemId: Long) {
        getNewsViewModel().onAction(NewsUiAction.MarkFeedRead(feedId, newestItemId))
    }

    /** IOS-7: reordenar un stack entero en una sola pasada secuencial. */
    fun deckReorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        getBoardContentViewModel().reorderCardsInStack(stackId, orderedCardIds)
    }

    fun newsMarkFolderRead(folderId: Long, newestItemId: Long) {
        getNewsViewModel().onAction(NewsUiAction.MarkFolderRead(folderId, newestItemId))
    }

    fun newsUpdateSettings(settings: NewsSettings) {
        getNewsViewModel().onAction(NewsUiAction.UpdateSettings(settings))
    }

    fun newsSyncPendingChanges() {
        getNewsViewModel().onAction(NewsUiAction.SyncPendingChanges)
    }

    fun newsOnScreenResumed() {
        getNewsViewModel().onAction(NewsUiAction.OnScreenResumed)
    }

    fun newsAutoSelectFirstUnreadFeed(): NewsFeed? {
        return getNewsViewModel().autoSelectFirstUnreadFeed()
    }

    // MARK: - Board Details Flow Wrappers

    /**
     * Get a wrapper for observing board activities.
     * Used by BoardDetailsSheet Activity tab.
     */
    fun observeBoardActivities(): FlowWrapper<List<Activity>> {
        return getBoardsListViewModel().boardActivities.asWrapper()
    }

    /**
     * Get a wrapper for observing activity loading state.
     */
    fun observeIsLoadingActivities(): FlowWrapper<Boolean> {
        return getBoardsListViewModel().isLoadingActivities.asWrapper()
    }

    // MARK: - Actions

    /**
     * Logout the current user and clear session.
     * Uses SettingsViewModel.logout() same as Android.
     */
    fun logout() {
        getSettingsViewModel().logout()
    }

    /**
     * Reloads saved credentials in the LoginViewModel.
     * Call this when returning to login screen after logout.
     */
    fun reloadLoginCredentials() {
        getLoginViewModel().reloadSavedCredentials()
    }

    /** Marca como atendido el `shouldNavigateToLogin` del logout; si no, se repite. */
    fun consumeLogoutNavigation() {
        getSettingsViewModel().onNavigatedToLogin()
    }

    // MARK: - Card Details Helpers (unwrap Result for iOS)

    /**
     * Get attachments for a card, returning the list directly (throws on failure).
     * This avoids Swift having to deal with Kotlin Result type.
     */
    @Throws(Exception::class)
    suspend fun getCardAttachments(cardId: Int, stackId: Int): List<Attachment> {
        return getBoardContentViewModel().getAttachments(cardId, stackId).getOrThrow()
    }

    /**
     * Borra un adjunto de una tarjeta.
     *
     * Existía en el ViewModel compartido y en Android desde siempre, pero **iOS no lo exponía**:
     * la pestaña de adjuntos era de sólo lectura y un fichero subido por error no había forma de
     * quitarlo desde el iPhone (medido el 2026-09-03).
     */
    @Throws(Exception::class)
    suspend fun deleteCardAttachment(cardId: Int, stackId: Int, attachmentId: Int) {
        getBoardContentViewModel()
            .deleteAttachment(cardId = cardId, stackId = stackId, attachmentId = attachmentId)
            .getOrThrow()
    }

    /**
     * Get comments for a card, returning the list directly (throws on failure).
     */
    @Throws(Exception::class)
    suspend fun getCardComments(cardId: Int): List<Comment> {
        return getBoardContentViewModel().getComments(cardId).getOrThrow()
    }

    /**
     * Get activity for a card, returning the list directly (throws on failure).
     */
    @Throws(Exception::class)
    suspend fun getCardActivity(cardId: Int): List<Activity> {
        return getBoardContentViewModel().getCardActivity(cardId).getOrThrow()
    }

    /**
     * Create a comment on a card, returning the created comment (throws on failure).
     */
    @Throws(Exception::class)
    suspend fun createCardComment(cardId: Int, message: String, parentId: Int?): Comment {
        return getBoardContentViewModel().createComment(cardId, message, parentId).getOrThrow()
    }

    // MARK: - Sync Operations

    /**
     * Discard a pending sync operation without syncing it to the server.
     */
    fun discardPendingOperation(operation: PendingSyncOperation) {
        getBoardsListViewModel().discardPendingOperation(operation)
    }
}

/**
 * Singleton instance for iOS to access Koin dependencies.
 * Usage in Swift: KoinIOSHelperKt.koinHelper.getLoginViewModel()
 */
val koinHelper = KoinIOSHelper()
