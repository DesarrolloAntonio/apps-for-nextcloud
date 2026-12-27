import SwiftUI
import ComposeApp

// MARK: - Board Details Sheet (Tabbed like Android)

/// Tabs in a `MistSegmented` (like the card detail, its sibling) and content in glass groups. The background
/// carries the board color, like the kanban. The bar, its back button and the sheets it opens (add user,
/// permissions, label editor) are native.
struct BoardDetailsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var detailsViewModel: BoardDetailsViewModelWrapper
    let board: Board
    @State private var selectedTab: BoardDetailsTab = .sharing
    @State private var isAddingUser = false

    init(board: Board) {
        self.board = board
        self._detailsViewModel = StateObject(wrappedValue: BoardDetailsViewModelWrapper(board: board))
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                MistSegmented(
                    items: BoardDetailsTab.allCases,
                    selection: $selectedTab,
                    title: { $0.title },
                    badge: { badgeCount(for: $0) }
                )
                .padding(.horizontal, MistScheme.pad)
                .padding(.top, 8)
                .padding(.bottom, 14)

                tabContent
            }
            .background(MistBackground(tint: Color(hex: detailsViewModel.currentBoard.color)))
            .navigationTitle(board.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "chevron.left")
                    }
                }
            }
            // The sheet to add a user is on top while it is open, and shows the same error.
            .errorAlert(isAddingUser ? nil : detailsViewModel.actionError) { detailsViewModel.dismissActionError() }
        }
    }

    private func badgeCount(for tab: BoardDetailsTab) -> Int {
        switch tab {
        case .sharing: return detailsViewModel.currentBoard.acl.count
        case .labels: return detailsViewModel.currentBoard.labels.count
        case .activity: return 0
        }
    }

    @ViewBuilder
    private var tabContent: some View {
        switch selectedTab {
        case .sharing:
            ShareTabView(
                board: detailsViewModel.currentBoard,
                searchedUsers: detailsViewModel.searchedUsers,
                isSearchingUsers: detailsViewModel.isSearchingUsers,
                showAddUserSheet: $isAddingUser,
                actionError: detailsViewModel.actionError,
                onErrorDismissed: { detailsViewModel.dismissActionError() },
                onSearchUsers: { query in detailsViewModel.searchUsers(query: query) },
                onClearSearch: { detailsViewModel.clearUserSearch() },
                onShareWithUser: { participant in detailsViewModel.shareBoard(participant: participant) },
                onRemoveUser: { acl in detailsViewModel.removeUser(aclId: acl.id) },
                onUpdatePermissions: { acl, canEdit, canShare, canManage in
                    detailsViewModel.updatePermissions(aclId: acl.id, canEdit: canEdit, canShare: canShare, canManage: canManage)
                }
            )
        case .labels:
            LabelsTabView(
                board: detailsViewModel.currentBoard,
                onCreateLabel: { title, color in detailsViewModel.createLabel(title: title, color: color) },
                onUpdateLabel: { labelId, title, color in detailsViewModel.updateLabel(labelId: labelId, title: title, color: color) },
                onDeleteLabel: { labelId in detailsViewModel.deleteLabel(labelId: labelId) }
            )
        case .activity:
            ActivityTabView(
                activities: detailsViewModel.activities,
                isLoading: detailsViewModel.isLoadingActivities
            )
        }
    }
}

/// The board detail tabs. With text and not only icons, like the web's sidebar.
enum BoardDetailsTab: CaseIterable, Hashable {
    case sharing, labels, activity

    var title: String {
        switch self {
        case .sharing: return String(localized: "Sharing")
        case .labels: return String(localized: "Labels")
        case .activity: return String(localized: "Activity")
        }
    }
}

// MARK: - Board Details ViewModel Wrapper

@MainActor
class BoardDetailsViewModelWrapper: ObservableObject {
    @Published private(set) var currentBoard: Board
    @Published private(set) var activities: [Activity] = []
    @Published private(set) var isLoadingActivities: Bool = true
    @Published private(set) var searchedUsers: [User] = []
    @Published private(set) var isSearchingUsers: Bool = false
    /// The failure of the last action on the board (sharing, permissions, labels).
    @Published private(set) var actionError: String?

    private let viewModel: BoardsListViewModel
    private var actionErrorCancellable: Cancellable?
    private var activitiesCancellable: Cancellable?
    private var loadingCancellable: Cancellable?
    private var uiStateCancellable: Cancellable?

    init(board: Board) {
        self.currentBoard = board
        self.viewModel = KoinHelper.shared.getBoardsListViewModel()
        // One that arrived after closing this sheet would be shown here as if it were of this board.
        viewModel.clearActionError()
        observeState()
        loadData()
    }

    private func observeState() {
        let actionErrorWrapper = KoinIOSHelperKt.koinHelper.observeBoardActionError()
        actionErrorCancellable = actionErrorWrapper.watch { [weak self] message in
            let shown = message.localized
            Task { @MainActor in
                self?.actionError = shown.isEmpty ? nil : shown
            }
        }

        // Observe activities
        let activitiesWrapper = KoinIOSHelperKt.koinHelper.observeBoardActivities()
        activitiesCancellable = activitiesWrapper.watch { [weak self] activities in
            Task { @MainActor in
                self?.activities = (activities as? [Activity]) ?? []
            }
        }

        // Observe loading state
        let loadingWrapper = KoinIOSHelperKt.koinHelper.observeIsLoadingActivities()
        loadingCancellable = loadingWrapper.watch { [weak self] isLoading in
            Task { @MainActor in
                self?.isLoadingActivities = isLoading.boolValue
            }
        }

        // Observe UI state for searched users and board updates
        let uiStateWrapper = KoinIOSHelperKt.koinHelper.observeBoardsListUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.searchedUsers = Array(state.searchedUsers)
                self?.isSearchingUsers = state.isSearchingUsers
                // Update board if it was refreshed. Only if it is THIS board: `selectBoard` goes to the network, and
                // one launched from another sheet that was closed quickly could arrive late and draw the previous board
                // here.
                if let updatedBoard = state.selectedBoard, updatedBoard.id == self?.currentBoard.id {
                    self?.currentBoard = updatedBoard
                }
            }
        }
    }

    private func loadData() {
        // Initialize selected board in ViewModel and load activity
        viewModel.initializeSelectedBoard(board: currentBoard)
        // …and complete it, as Android does (`DeckNavigation` → `selectBoard`). The board that arrives from the
        // list comes from `observeBoards`, which joins the board with its ACL but NOT with its labels, so the Labels
        // tab would say "No labels yet". `selectBoard` refreshes from the server and rereads from Room with the
        // labels; offline, it keeps the ones from Room.
        viewModel.selectBoard(boardId: currentBoard.id)
        viewModel.loadBoardActivity(boardId: currentBoard.id)
    }

    func dismissActionError() {
        actionError = nil
        viewModel.clearActionError()
    }

    // MARK: - Share Actions

    func searchUsers(query: String) {
        viewModel.searchUsers(query: query)
    }

    func clearUserSearch() {
        viewModel.clearUserSearch()
    }

    func shareBoard(participant: User) {
        viewModel.shareBoard(boardId: currentBoard.id, participant: participant)
    }

    func removeUser(aclId: Int32) {
        viewModel.removeUserFromBoard(boardId: currentBoard.id, aclId: aclId)
    }

    func updatePermissions(aclId: Int32, canEdit: Bool, canShare: Bool, canManage: Bool) {
        viewModel.updateBoardPermissions(
            boardId: currentBoard.id,
            aclId: aclId,
            canEdit: canEdit,
            canShare: canShare,
            canManage: canManage
        )
    }

    // MARK: - Label Actions

    func createLabel(title: String, color: String) {
        viewModel.createLabel(boardId: currentBoard.id, title: title, color: color)
    }

    func updateLabel(labelId: Int32, title: String, color: String) {
        viewModel.updateLabel(boardId: currentBoard.id, labelId: labelId, title: title, color: color)
    }

    func deleteLabel(labelId: Int32) {
        viewModel.deleteLabel(boardId: currentBoard.id, labelId: labelId)
    }

    deinit {
        actionErrorCancellable?.cancel()
        activitiesCancellable?.cancel()
        loadingCancellable?.cancel()
        uiStateCancellable?.cancel()
        // Capture viewModel before Task to avoid capturing self
        let vm = viewModel
        Task { @MainActor in
            vm.clearSelectedBoard()
            vm.clearBoardActivity()
            vm.clearUserSearch()
        }
    }
}

// MARK: - Share Tab

struct ShareTabView: View {
    let board: Board
    let searchedUsers: [User]
    let isSearchingUsers: Bool
    @Binding var showAddUserSheet: Bool
    let actionError: String?
    let onErrorDismissed: () -> Void
    let onSearchUsers: (String) -> Void
    let onClearSearch: () -> Void
    let onShareWithUser: (User) -> Void
    let onRemoveUser: (AclRule) -> Void
    let onUpdatePermissions: (AclRule, Bool, Bool, Bool) -> Void

    @State private var searchQuery = ""
    @State private var userToRemove: AclRule?
    @State private var userToEdit: AclRule?

    /// The server only lets share and change permissions with these, so nothing that would fail is offered. Same
    /// rules as Android (`ShareTabContent`).
    private var canManage: Bool { board.permissions.manage }
    private var canShare: Bool { canManage || board.permissions.share }

    var body: some View {
        ScrollView {
            VStack(spacing: 26) {
                peopleGroup
                relatedResourcesSection
            }
            .padding(.top, 4)
            .padding(.bottom, 36)
        }
        .scrollIndicators(.hidden)
        .sheet(isPresented: $showAddUserSheet) {
            AddUserSheet(
                searchQuery: $searchQuery,
                searchedUsers: searchedUsers,
                isSearching: isSearchingUsers,
                onSearch: onSearchUsers,
                onClear: onClearSearch,
                onSelect: { user in
                    onShareWithUser(user)
                    showAddUserSheet = false
                    searchQuery = ""
                    onClearSearch()
                }
            )
            .errorAlert(actionError, onDismiss: onErrorDismissed)
        }
        .alert("Remove user", isPresented: .init(
            get: { userToRemove != nil },
            set: { if !$0 { userToRemove = nil } }
        )) {
            Button("Cancel", role: .cancel) { userToRemove = nil }
            Button("Remove", role: .destructive) {
                if let acl = userToRemove {
                    onRemoveUser(acl)
                }
                userToRemove = nil
            }
        } message: {
            if let acl = userToRemove {
                Text("Remove \(acl.participant.displayname ?? acl.participant.uid) from this board?")
            }
        }
        .sheet(item: $userToEdit) { acl in
            EditPermissionsSheet(
                acl: acl,
                canManage: canManage,
                onSave: { canEdit, canShare, canManage in
                    onUpdatePermissions(acl, canEdit, canShare, canManage)
                }
            )
        }
    }

    private var peopleGroup: some View {
        let acl = Array(board.acl)
        let ownerName = board.owner.displayname ?? board.owner.uid
        return VStack(spacing: 0) {
            MistGroupLabel(String(localized: "People"))
            MistGroup {
                if canShare {
                    MistRow(title: String(localized: "Add user"),
                            subtitle: String(localized: "Share with a user, group or team"),
                            systemImage: "person.badge.plus",
                            accent: .sky,
                            action: { showAddUserSheet = true }) {
                        MistDisclosure()
                    }
                }

                MistRow(title: ownerName,
                        subtitle: String(localized: "Board owner"),
                        systemImage: "person.fill",
                        accent: .sage,
                        avatar: ownerName,
                        isLast: acl.isEmpty)

                ForEach(Array(acl.enumerated()), id: \.element.id) { index, rule in
                    sharedUserRow(acl: rule, isLast: index == acl.count - 1)
                }
            }
            if acl.isEmpty {
                MistGroupFooter(String(localized: "No shared users yet"))
            }
        }
    }

    private func sharedUserRow(acl: AclRule, isLast: Bool) -> some View {
        let name = acl.participant.displayname ?? acl.participant.uid
        return MistRow(title: name,
                       subtitle: acl.isGroup ? String(localized: "Group") : nil,
                       systemImage: acl.isGroup ? "person.2.fill" : "person.fill",
                       accent: .sky,
                       avatar: name,
                       isLast: isLast,
                       labelAction: canShare ? { userToEdit = acl } : nil) {
            MistChip(acl.permissionEdit ? String(localized: "Can edit") : String(localized: "View only"),
                     accent: acl.permissionEdit ? .sage : .lilac)
            if canShare {
                MistMoreMenu {
                    Button {
                        userToEdit = acl
                    } label: {
                        SwiftUI.Label("Edit permissions", systemImage: "pencil")
                    }
                    if canManage {
                        Button(role: .destructive) {
                            userToRemove = acl
                        } label: {
                            SwiftUI.Label("Remove", systemImage: "trash")
                        }
                    }
                }
            }
        }
    }

    private var relatedResourcesSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Related resources"))
            MistGroupFooter(String(localized: "Anything shared with the same group of people will show up here"))
                .padding(.top, -8)
        }
    }
}

// MARK: - Add User Sheet

struct AddUserSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var searchQuery: String
    let searchedUsers: [User]
    let isSearching: Bool
    let onSearch: (String) -> Void
    let onClear: () -> Void
    let onSelect: (User) -> Void

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // Search bar
                HStack {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(.secondary)
                    TextField("Search users...", text: $searchQuery)
                        .textFieldStyle(.plain)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: searchQuery) { _, newValue in
                            if newValue.count >= 2 {
                                onSearch(newValue)
                            } else {
                                onClear()
                            }
                        }
                    if !searchQuery.isEmpty {
                        Button {
                            searchQuery = ""
                            onClear()
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding()
                .background(Color(.systemGray6))
                .clipShape(RoundedRectangle(cornerRadius: 10))
                .padding()

                // Results
                if isSearching {
                    ProgressView()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if searchedUsers.isEmpty && !searchQuery.isEmpty {
                    ContentUnavailableView("No users found", systemImage: "person.slash")
                } else {
                    List(searchedUsers, id: \.id) { user in
                        Button {
                            onSelect(user)
                        } label: {
                            HStack(spacing: 12) {
                                ZStack {
                                    Circle().fill(.blue).frame(width: 40, height: 40)
                                    Text(String(user.displayName.prefix(1)).uppercased())
                                        .font(.headline)
                                        .foregroundStyle(.white)
                                }
                                VStack(alignment: .leading) {
                                    Text(user.displayName)
                                        .font(.body)
                                    Text(user.id)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                            }
                        }
                        .foregroundStyle(.primary)
                    }
                    .listStyle(.plain)
                }

                Spacer()
            }
            .navigationTitle("Add user")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
            }
        }
    }
}

// MARK: - Edit Permissions Sheet

struct EditPermissionsSheet: View {
    @Environment(\.dismiss) private var dismiss
    let acl: AclRule
    /// `manage` on the board. With only `share`, what can be changed is who edits.
    let canManage: Bool
    let onSave: (Bool, Bool, Bool) -> Void

    @State private var allowsEditing: Bool
    @State private var allowsSharing: Bool
    @State private var allowsManaging: Bool

    init(acl: AclRule, canManage: Bool, onSave: @escaping (Bool, Bool, Bool) -> Void) {
        self.acl = acl
        self.canManage = canManage
        self.onSave = onSave
        self._allowsEditing = State(initialValue: acl.permissionEdit)
        self._allowsSharing = State(initialValue: acl.permissionShare)
        self._allowsManaging = State(initialValue: acl.permissionManage)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle().fill(.blue).frame(width: 44, height: 44)
                            Text(String((acl.participant.displayname ?? acl.participant.uid).prefix(1)).uppercased())
                                .font(.headline)
                                .foregroundStyle(.white)
                        }
                        Text(acl.participant.displayname ?? acl.participant.uid)
                            .font(.headline)
                    }
                }

                Section("Permissions") {
                    Toggle("Can edit", isOn: $allowsEditing)
                    if canManage {
                        Toggle("Can share", isOn: $allowsSharing)
                        Toggle("Can manage", isOn: $allowsManaging)
                    }
                }
            }
            .navigationTitle("Edit permissions")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(allowsEditing, allowsSharing, allowsManaging)
                        dismiss()
                    }
                }
            }
        }
    }
}

// Make AclRule Identifiable for sheet(item:)
extension AclRule: @retroactive Identifiable {
    public typealias ID = Int32
}

// MARK: - Labels Tab

struct LabelsTabView: View {
    let board: Board
    let onCreateLabel: (String, String) -> Void
    let onUpdateLabel: (Int32, String, String) -> Void
    let onDeleteLabel: (Int32) -> Void

    @State private var showCreateSheet = false
    @State private var labelToEdit: ComposeApp.Label?
    @State private var labelToDelete: ComposeApp.Label?

    var body: some View {
        let labels = Array(board.labels)
        let canManage = board.permissions.manage
        return ScrollView {
            VStack(spacing: 0) {
                MistGroupLabel(String(localized: "Labels"))
                if canManage || !labels.isEmpty {
                    MistGroup {
                        if canManage {
                            MistRow(title: String(localized: "Create label"),
                                    systemImage: "plus",
                                    accent: .lilac,
                                    isLast: labels.isEmpty,
                                    action: { showCreateSheet = true }) {
                                MistDisclosure()
                            }
                        }
                        ForEach(Array(labels.enumerated()), id: \.element.id) { index, label in
                            labelRow(label: label, canManage: canManage, isLast: index == labels.count - 1)
                        }
                    }
                }
                if labels.isEmpty {
                    MistGroupFooter(String(localized: "No labels yet. Create labels to organize your cards."))
                }
            }
            .padding(.top, 4)
            .padding(.bottom, 36)
        }
        .scrollIndicators(.hidden)
        .sheet(isPresented: $showCreateSheet) {
            LabelEditorSheet(
                label: nil,
                onSave: { title, color in
                    onCreateLabel(title, color)
                }
            )
        }
        .sheet(item: $labelToEdit) { label in
            LabelEditorSheet(
                label: label,
                onSave: { title, color in
                    onUpdateLabel(label.id, title, color)
                }
            )
        }
        .alert("Delete label", isPresented: .init(
            get: { labelToDelete != nil },
            set: { if !$0 { labelToDelete = nil } }
        )) {
            Button("Cancel", role: .cancel) { labelToDelete = nil }
            Button("Delete", role: .destructive) {
                if let label = labelToDelete {
                    onDeleteLabel(label.id)
                }
                labelToDelete = nil
            }
        } message: {
            if let label = labelToDelete {
                Text("Are you sure you want to delete \"\(label.title)\"? This will remove the label from all cards.")
            }
        }
    }

    /// Tapping the row edits the label; the ⋯ holds both actions.
    @ViewBuilder
    private func labelRow(label: ComposeApp.Label, canManage: Bool, isLast: Bool) -> some View {
        if canManage {
            MistRow(title: label.title,
                    systemImage: "tag.fill",
                    tileColor: Color(hex: label.color),
                    isLast: isLast,
                    labelAction: { labelToEdit = label }) {
                MistMoreMenu {
                    Button {
                        labelToEdit = label
                    } label: {
                        SwiftUI.Label("Edit label", systemImage: "pencil")
                    }
                    Button(role: .destructive) {
                        labelToDelete = label
                    } label: {
                        SwiftUI.Label("Delete label", systemImage: "trash")
                    }
                }
            }
        } else {
            MistRow(title: label.title,
                    systemImage: "tag.fill",
                    tileColor: Color(hex: label.color),
                    isLast: isLast)
        }
    }
}

// MARK: - Label Editor Sheet

struct LabelEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    let label: ComposeApp.Label?
    let onSave: (String, String) -> Void

    @State private var title: String
    @State private var selectedColor: String

    init(label: ComposeApp.Label?, onSave: @escaping (String, String) -> Void) {
        self.label = label
        self.onSave = onSave
        self._title = State(initialValue: label?.title ?? "")
        self._selectedColor = State(initialValue: label?.color ?? "31CC7C")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Label name") {
                    TextField("Enter label name", text: $title)
                }

                Section("Color") {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 5), spacing: 12) {
                        ForEach(cardColorPalette, id: \.self) { colorHex in
                            colorOption(colorHex: colorHex)
                        }
                    }
                    .padding(.vertical, 8)
                }

                Section("Preview") {
                    HStack {
                        ZStack {
                            RoundedRectangle(cornerRadius: 8)
                                .fill(Color(hex: selectedColor).opacity(0.2))
                                .frame(width: 40, height: 40)
                            Image(systemName: "tag.fill")
                                .foregroundStyle(Color(hex: selectedColor))
                        }
                        Text(title.isEmpty ? String(localized: "Label preview") : title)
                            .foregroundStyle(Color(hex: selectedColor))
                    }
                }
            }
            .navigationTitle(label == nil ? "Create label" : "Edit label")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(label == nil ? "Create" : "Save") {
                        onSave(title.trimmingCharacters(in: .whitespaces), selectedColor)
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }

    private func colorOption(colorHex: String) -> some View {
        Button {
            selectedColor = colorHex
        } label: {
            ZStack {
                Circle()
                    .fill(Color(hex: colorHex))
                    .frame(width: 44, height: 44)
                if selectedColor.lowercased() == colorHex.lowercased() {
                    Circle()
                        .strokeBorder(Color.primary, lineWidth: 3)
                        .frame(width: 44, height: 44)
                    Image(systemName: "checkmark")
                        .foregroundStyle(.white)
                        .fontWeight(.bold)
                }
            }
        }
        .buttonStyle(.plain)
    }
}

// Make Label Identifiable for sheet(item:)
extension ComposeApp.Label: @retroactive Identifiable {
    public typealias ID = Int32
}

// MARK: - Activity Tab

struct ActivityTabView: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.colorScheme) private var colorScheme
    let activities: [Activity]
    let isLoading: Bool

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                MistGroupLabel(String(localized: "Recent activity"))

                if isLoading {
                    ProgressView()
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 32)
                } else if activities.isEmpty {
                    MistGroup { emptyActivityState }
                } else {
                    MistGroup {
                        ForEach(Array(activities.enumerated()), id: \.element.activityId) { index, activity in
                            activityRow(activity: activity, isLast: index == activities.count - 1)
                        }
                    }
                }
            }
            .padding(.top, 4)
            .padding(.bottom, 36)
        }
        .scrollIndicators(.hidden)
    }

    private var emptyActivityState: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(spacing: 8) {
            Image(systemName: "clock.arrow.circlepath")
                .font(.system(size: 36))
                .foregroundStyle(s.tertiary)
            Text("No activity yet")
                .font(.system(size: 17))
                .foregroundStyle(s.secondary)
            Text("Board activity will appear here")
                .font(.system(size: 13))
                .foregroundStyle(s.tertiary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 28)
    }

    private func activityRow(activity: Activity, isLast: Bool) -> some View {
        let s = MistScheme.current(colorScheme)
        return HStack(alignment: .top, spacing: 13) {
            MistAvatar(name: activity.user, accent: .lilac)

            VStack(alignment: .leading, spacing: 4) {
                Text(activity.subject)
                    .font(.system(size: 15))
                    .foregroundStyle(s.label)
                    .lineLimit(3)

                HStack(spacing: 8) {
                    Text(activity.user)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(accent.mistInk(dark: s.isDark))
                    Text(ServerDates.formatDateTime(activity.datetime))
                        .font(.system(size: 13))
                        .foregroundStyle(s.secondary)
                }

                if !activity.objectName.isEmpty {
                    Text(activity.objectName)
                        .font(.system(size: 13))
                        .foregroundStyle(s.tertiary)
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            if !isLast {
                Rectangle()
                    .fill(s.separator)
                    .frame(height: 0.5)
                    .padding(.leading, 62)
            }
        }
    }
}
