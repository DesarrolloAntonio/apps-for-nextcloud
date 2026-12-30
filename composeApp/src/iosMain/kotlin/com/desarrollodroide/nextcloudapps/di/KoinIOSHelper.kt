package com.desarrollodroide.nextcloudapps.di

import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.PendingSyncOutcome
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ExportShareDestinationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.ImportSharedItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.share.toJson
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TravelSummary
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TravelYear
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripLine
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripRanking
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.areaOnMap
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cluster
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.lines
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.matching
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.rankedBy
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.travelCalendar
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.travelSummary
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.BookmarksViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.UpcomingCardsViewModel
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.ui.models.ManualLoginState
import com.desarrollodroide.nextcloudapps.feature.login.viewmodel.LoginViewModel
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.isSyncFailure
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.settings.ui.models.SettingsState
import com.desarrollodroide.nextcloudapps.feature.settings.viewmodel.SettingsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskListsUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.AddressSearchUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PickedImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PlaceFormUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripImportUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripShareUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.AddressSearchViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.PlaceFormViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripImportViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripShareViewModel
import com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel.TripbookViewModel
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.util.FlowWrapper
import com.desarrollodroide.nextcloudapps.util.asWrapper
import com.desarrollodroide.nextcloudapps.util.toByteArray
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import platform.Foundation.NSData
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * Helper class to provide Koin dependencies to iOS/Swift code.
 * This class exposes ViewModels and other dependencies needed by SwiftUI.
 *
 * IMPORTANT: ViewModels are cached here to ensure the same instance
 * is used across the app. This is critical for state observation to work correctly.
 */
class KoinIOSHelper : KoinComponent {

    // MARK: - Cached ViewModels (lazy to ensure single instance per helper)

    // Login and Settings survive the session on purpose: they drive the logout itself and the
    // return to the login screen.
    private val loginViewModel: LoginViewModel by lazy { get() }
    private val settingsViewModel: SettingsViewModel by lazy { get() }

    // These are Koin `single`s: asking for them again gives the same instance, so they outlive the session too and
    // each one handles the change of account by itself.
    private val boardsListViewModel: BoardsListViewModel by lazy {
        // Its state stops following the boards a few seconds after the last screen that looks at it closes. The next
        // one opens with that state, and after signing in with another account it would be the boards of the previous
        // one. Watching it costs nothing: what it is made of is in memory.
        get<BoardsListViewModel>().also { it.viewModelScope.launch { it.uiState.collect {} } }
    }
    private val boardContentViewModel: BoardContentViewModel by lazy { get() }
    private val newsViewModel: NewsViewModel by lazy { get() }

    // The rest can NOT be `by lazy`.
    //
    // This helper is a process-wide singleton and each of these VMs captures the account in its `init` without
    // reading it again. `by lazy` gives no way to drop them: after logging out and signing in with another account
    // on the same server —without killing the app— Bookmarks would still decide which folders are "mine" with the
    // PREVIOUS user. See [resetFeatureViewModels], which is called when the session has really ended.
    private var upcomingCardsViewModelRef: UpcomingCardsViewModel? = null
    private var bookmarksViewModelRef: BookmarksViewModel? = null
    private var notesViewModelRef: NotesViewModel? = null
    private var tripbookViewModelRef: TripbookViewModel? = null
    private var placeFormViewModelRef: PlaceFormViewModel? = null
    private var addressSearchViewModelRef: AddressSearchViewModel? = null
    private var tripImportViewModelRef: TripImportViewModel? = null
    private var tripShareViewModelRef: TripShareViewModel? = null
    private var tasksViewModelRef: TasksViewModel? = null
    private var taskListsViewModelRef: TaskListsViewModel? = null

    private val upcomingCardsViewModel: UpcomingCardsViewModel
        get() = upcomingCardsViewModelRef ?: get<UpcomingCardsViewModel>().also { upcomingCardsViewModelRef = it }
    private val bookmarksViewModel: BookmarksViewModel
        get() = bookmarksViewModelRef ?: get<BookmarksViewModel>().also { bookmarksViewModelRef = it }
    private val notesViewModel: NotesViewModel
        get() = notesViewModelRef ?: get<NotesViewModel>().also { notesViewModelRef = it }
    private val tripbookViewModel: TripbookViewModel
        get() = tripbookViewModelRef ?: get<TripbookViewModel>().also { tripbookViewModelRef = it }
    private val placeFormViewModel: PlaceFormViewModel
        get() = placeFormViewModelRef ?: get<PlaceFormViewModel>().also { placeFormViewModelRef = it }
    private val addressSearchViewModel: AddressSearchViewModel
        get() = addressSearchViewModelRef ?: get<AddressSearchViewModel>().also { addressSearchViewModelRef = it }
    private val tripImportViewModel: TripImportViewModel
        get() = tripImportViewModelRef ?: get<TripImportViewModel>().also { tripImportViewModelRef = it }
    private val tripShareViewModel: TripShareViewModel
        get() = tripShareViewModelRef ?: get<TripShareViewModel>().also { tripShareViewModelRef = it }
    private val tasksViewModel: TasksViewModel
        get() = tasksViewModelRef ?: get<TasksViewModel>().also { tasksViewModelRef = it }
    private val taskListsViewModel: TaskListsViewModel
        get() = taskListsViewModelRef ?: get<TaskListsViewModel>().also { taskListsViewModelRef = it }

    /**
     * Releases the ViewModels that do not follow the session, so the next one creates them from scratch.
     *
     * It is called from Swift when the session HAS ended, not when the logout is triggered: cancelling along the way
     * would leave it half done.
     *
     * Their work is cancelled too. Nobody calls `ViewModel.clear()` here, and what they observe never ends: without
     * this, each change of account would leave as many more watching the database until the app is closed. Not at once,
     * so that they finish saving what was being written.
     */
    fun resetFeatureViewModels() {
        val old = listOfNotNull(
            upcomingCardsViewModelRef, bookmarksViewModelRef, notesViewModelRef, tripbookViewModelRef,
            placeFormViewModelRef, addressSearchViewModelRef, tripImportViewModelRef, tripShareViewModelRef,
            tasksViewModelRef, taskListsViewModelRef
        )
        MainScope().launch {
            delay(30.seconds)
            old.forEach { it.viewModelScope.cancel() }
        }
        upcomingCardsViewModelRef = null
        bookmarksViewModelRef = null
        notesViewModelRef = null
        tripbookViewModelRef = null
        placeFormViewModelRef = null
        addressSearchViewModelRef = null
        tripImportViewModelRef = null
        tripShareViewModelRef = null
        tasksViewModelRef = null
        taskListsViewModelRef = null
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

    fun getTripbookViewModel(): TripbookViewModel = tripbookViewModel

    fun getPlaceFormViewModel(): PlaceFormViewModel = placeFormViewModel

    fun getAddressSearchViewModel(): AddressSearchViewModel = addressSearchViewModel

    fun getTripImportViewModel(): TripImportViewModel = tripImportViewModel

    fun getTripShareViewModel(): TripShareViewModel = tripShareViewModel

    fun getTasksViewModel(): TasksViewModel = tasksViewModel

    fun getTaskListsViewModel(): TaskListsViewModel = taskListsViewModel

    // MARK: - Rejected session

    /** `true` while the server rejects the stored session. See `SessionUseCase.sessionRejected`. */
    fun observeSessionRejected(): FlowWrapper<Boolean> = get<SessionUseCase>().sessionRejected.asWrapper()

    /** Drops the rejected session and keeps the local data. See `SessionUseCase.signInAgain`. */
    @Throws(Exception::class)
    suspend fun signInAgain() {
        get<SessionUseCase>().signInAgain()
    }

    // MARK: - Repositories & UseCases (for auth state checking)

    /**
     * Uploads what was left without network in every module (see
     * `SyncAllPendingChangesUseCase`). `PendingSyncCoordinator` calls it when the app returns to
     * the foreground, when it leaves it and from the background task.
     */
    @Throws(Exception::class)
    suspend fun syncAllPendingChanges(): PendingSyncOutcome = get<SyncAllPendingChangesUseCase>()()

    /** How many changes are left to upload, to avoid scheduling the background task in vain. */
    @Throws(Exception::class)
    suspend fun pendingChangesCount(): Int = get<SyncAllPendingChangesUseCase>().pendingCount()

    // MARK: - Share Extension (see usecase/share/ShareExtensionContract.kt)

    /**
     * The destinations of the share extension (boards, stacks, cards, categories, notes and
     * folders) as JSON, taken from the cache. `null` without a session. `ShareExtensionBridge`
     * writes it into the App Group container.
     */
    @Throws(Exception::class)
    suspend fun exportShareDestinations(): String? = get<ExportShareDestinationsUseCase>()()?.toJson()

    /**
     * Moves the extension's queue (`share-queue.json`) into Room. Returns the ids that can now be
     * removed from the queue; the rest is retried next time.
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
     * Its `shouldNavigateToLogin` flag tells when the logout has finished.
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
     * How the screen of a board opens. The ViewModel is one for all the boards, and until it is told which one to load
     * its state is the one of the last board that was open.
     */
    fun openingBoardUiState(): BoardUiState = BoardUiState()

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

    /** Whether [error] of the News state is a sync that failed, and not a change such as adding a feed. */
    fun isNewsSyncFailure(error: UiText): Boolean = error.isSyncFailure()

    // MARK: - Notes Flow Wrappers

    /**
     * Get a wrapper for observing NotesViewModel's UI state.
     * Contains: notes, categories, selectedNote, edit state, filters, sort, view mode
     */
    fun observeNotesUiState(): FlowWrapper<NotesUiState> {
        return getNotesViewModel().uiState.asWrapper()
    }

    /**
     * How the Notes screen opens: with what there is, but on the list. SwiftUI opens a note when it sees the selection
     * change, so one that was left open has to arrive once the list is there.
     */
    fun openingNotesUiState(): NotesUiState =
        getNotesViewModel().uiState.value.copy(selectedNote = null, isEditing = false)

    // MARK: - Tripbook

    fun observeTripbookUiState(): FlowWrapper<TripbookUiState> = getTripbookViewModel().uiState.asWrapper()

    fun observePlaceFormUiState(): FlowWrapper<PlaceFormUiState> = getPlaceFormViewModel().uiState.asWrapper()

    fun observeAddressSearchUiState(): FlowWrapper<AddressSearchUiState> =
        getAddressSearchViewModel().uiState.asWrapper()

    fun observeTripImportUiState(): FlowWrapper<TripImportUiState> = getTripImportViewModel().uiState.asWrapper()

    fun observeTripShareUiState(): FlowWrapper<TripShareUiState> = getTripShareViewModel().uiState.asWrapper()

    /**
     * For a form that opens: its ViewModel starts from nothing. Here nobody clears the one before when its screen
     * closes, and opening the same place again would bring back what was discarded.
     */
    fun startPlaceForm() {
        placeFormViewModelRef?.viewModelScope?.cancel()
        placeFormViewModelRef = null
    }

    /** The same for looking for an address: what was written the last time is not there. */
    fun startAddressSearch() {
        addressSearchViewModelRef?.viewModelScope?.cancel()
        addressSearchViewModelRef = null
    }

    /** The same for bringing photos: what an import that was left alone ends with is not of the next one. */
    fun startTripImport() {
        tripImportViewModelRef?.viewModelScope?.cancel()
        tripImportViewModelRef = null
    }

    /**
     * Keeps the [count] photos the user has chosen, to take them up when there is a connection. [read] is asked for
     * them one by one, by their place among the chosen ones, and answers with the image and its type, or with nothing if
     * it cannot be read.
     */
    fun tripbookAddPhotos(placeId: String, count: Int, read: (index: Int, onRead: (NSData?, String) -> Unit) -> Unit) {
        val images = List(count) { index ->
            suspend {
                suspendCancellableCoroutine<PickedImage?> { continuation ->
                    read(index) { image, mime ->
                        continuation.resume(image?.let { PickedImage(it.toByteArray(), mime) })
                    }
                }
            }
        }
        getTripbookViewModel().addPhotos(placeId, images)
    }

    /** What the trips add up to: in all, or in a [year]. */
    fun travelSummary(trips: List<TripDetails>, year: Int?): TravelSummary = trips.travelSummary(year)

    fun travelCalendar(trips: List<TripDetails>): List<TravelYear> = trips.travelCalendar()
    fun rankedTrips(trips: List<TripDetails>, ranking: TripRanking): List<TripDetails> = trips.rankedBy(ranking)

    /** The parts of the way of a trip, each with the number of its day. */
    fun tripLines(trip: TripDetails, day: Int?): List<TripLine> = trip.lines(day)

    /** The corners of what the map of a trip has to show. */
    fun tripArea(trip: TripDetails, day: Int?): List<GeoPoint> = trip.areaOnMap(day)

    /** The trips whose starts would be one on top of another at [zoom], in groups. All of them have one. */
    fun tripGroups(trips: List<TripDetails>, zoom: Double, radius: Double): List<List<TripDetails>> =
        cluster(trips, zoom, radius) { trip -> trip.stops.firstNotNullOf { it.position } }.map { it.items }

    /** The stops that would be one on top of another at [zoom], in groups. */
    fun stopGroups(stops: List<TripStop>, zoom: Double, radius: Double): List<List<TripStop>> =
        cluster(stops.filter { it.position != null }, zoom, radius) { it.position!! }.map { it.items }

    /** The same for the places. */
    fun placeGroups(places: List<PlaceItem>, zoom: Double, radius: Double): List<List<PlaceItem>> =
        cluster(places.filter { it.place.hasPosition }, zoom, radius) {
            GeoPoint(it.place.latitude!!, it.place.longitude!!)
        }.map { it.items }

    /** The places whose name, address or notes have [query], by their name. */
    fun placesMatching(places: List<PlaceItem>, query: String): List<PlaceItem> =
        places.matching(PlaceFilter(query = query, sort = PlaceSort.NAME))

    // MARK: - Tasks Flow Wrappers

    /** Get a wrapper for observing TasksViewModel's UI state. */
    fun observeTasksUiState(): FlowWrapper<TasksUiState> {
        return getTasksViewModel().uiState.asWrapper()
    }

    fun observeTaskListsUiState(): FlowWrapper<TaskListsUiState> = getTaskListsViewModel().uiState.asWrapper()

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

    /** The list of the whole account is on screen: with the "All" filter, only then are its articles loaded. */
    fun newsSetArticlesPaneVisible(visible: Boolean) {
        getNewsViewModel().onAction(NewsUiAction.SetArticlesPaneVisible(visible))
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

    /** `folderId = null` moves the feed to the root. */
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

    /** Reorders a whole stack in a single sequential pass. */
    fun deckReorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        getBoardContentViewModel().reorderCardsInStack(stackId, orderedCardIds)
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

    // MARK: - Board Details Flow Wrappers

    /**
     * Get a wrapper for observing board activities.
     * Used by BoardDetailsSheet Activity tab.
     */
    fun observeBoardActivities(): FlowWrapper<List<Activity>> {
        return getBoardsListViewModel().boardActivities.asWrapper()
    }

    /**
     * The failure of the last action of the board details (sharing, permissions, labels). Empty = none: a
     * [FlowWrapper] cannot carry `null`.
     */
    fun observeBoardActionError(): FlowWrapper<UiText> {
        return getBoardsListViewModel().actionError.map { it ?: UiText.Raw("") }.asWrapper()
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

    /** Marks the logout's `shouldNavigateToLogin` as handled; otherwise it repeats. */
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

    /** Deletes an attachment of a card. [type] is the attachment's own: the server keeps each type in its place. */
    @Throws(Exception::class)
    suspend fun deleteCardAttachment(cardId: Int, stackId: Int, attachmentId: Int, type: String) {
        getBoardContentViewModel()
            .deleteAttachment(cardId = cardId, stackId = stackId, attachmentId = attachmentId, type = type)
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
