import SwiftUI
import ComposeApp

// MARK: - Board Details Sheet (Tabbed like Android)

struct BoardDetailsSheet: View {
    @Environment(\.appAccent) private var accent
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @StateObject private var detailsViewModel: BoardDetailsViewModelWrapper
    let board: Board
    @State private var selectedTab = 0

    init(board: Board) {
        self.board = board
        self._detailsViewModel = StateObject(wrappedValue: BoardDetailsViewModelWrapper(board: board))
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                tabPicker
                tabContent
            }
            .background(detailsBackground)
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
        }
    }

    private var tabPicker: some View {
        HStack(spacing: 0) {
            tabButton(icon: "square.and.arrow.up", index: 0)
            tabButton(icon: "tag", index: 1)
            tabButton(icon: "bolt", index: 2)
        }
        .padding(.horizontal)
        .padding(.vertical, 8)
    }

    private func tabButton(icon: String, index: Int) -> some View {
        Button {
            withAnimation { selectedTab = index }
        } label: {
            VStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.title3)
                    .foregroundStyle(selectedTab == index ? accent : .secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                Rectangle()
                    .fill(selectedTab == index ? accent : .clear)
                    .frame(height: 2)
            }
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private var tabContent: some View {
        switch selectedTab {
        case 0:
            ShareTabView(
                board: detailsViewModel.currentBoard,
                searchedUsers: detailsViewModel.searchedUsers,
                isSearchingUsers: detailsViewModel.isSearchingUsers,
                onSearchUsers: { query in detailsViewModel.searchUsers(query: query) },
                onClearSearch: { detailsViewModel.clearUserSearch() },
                onShareWithUser: { userName in detailsViewModel.shareBoard(userName: userName) },
                onRemoveUser: { acl in detailsViewModel.removeUser(aclId: acl.id) },
                onUpdatePermissions: { acl, canEdit, canShare, canManage in
                    detailsViewModel.updatePermissions(aclId: acl.id, canEdit: canEdit, canShare: canShare, canManage: canManage)
                }
            )
        case 1:
            LabelsTabView(
                board: detailsViewModel.currentBoard,
                onCreateLabel: { title, color in detailsViewModel.createLabel(title: title, color: color) },
                onUpdateLabel: { labelId, title, color in detailsViewModel.updateLabel(labelId: labelId, title: title, color: color) },
                onDeleteLabel: { labelId in detailsViewModel.deleteLabel(labelId: labelId) }
            )
        case 2:
            ActivityTabView(
                activities: detailsViewModel.activities,
                isLoading: detailsViewModel.isLoadingActivities
            )
        default:
            EmptyView()
        }
    }

    private var detailsBackground: some View {
        LinearGradient(
            colors: colorScheme == .dark ? [
                Color(hex: "000000"),
                Color(hex: "1C1C1E")
            ] : [
                Color(hex: "F3F6FF"),
                Color(hex: "E8EDFF").opacity(0.5),
                Color.white
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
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

    private let viewModel: BoardsListViewModel
    private var activitiesCancellable: Cancellable?
    private var loadingCancellable: Cancellable?
    private var uiStateCancellable: Cancellable?

    init(board: Board) {
        self.currentBoard = board
        self.viewModel = KoinHelper.shared.getBoardsListViewModel()
        observeState()
        loadData()
    }

    private func observeState() {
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
                // Update board if it was refreshed
                if let updatedBoard = state.selectedBoard {
                    self?.currentBoard = updatedBoard
                }
            }
        }
    }

    private func loadData() {
        // Initialize selected board in ViewModel and load activity
        viewModel.initializeSelectedBoard(board: currentBoard)
        viewModel.loadBoardActivity(boardId: currentBoard.id)
    }

    // MARK: - Share Actions

    func searchUsers(query: String) {
        viewModel.searchUsers(query: query)
    }

    func clearUserSearch() {
        viewModel.clearUserSearch()
    }

    func shareBoard(userName: String) {
        viewModel.shareBoard(boardId: currentBoard.id, userName: userName)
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
    @Environment(\.appAccent) private var accent
    let board: Board
    let searchedUsers: [User]
    let isSearchingUsers: Bool
    let onSearchUsers: (String) -> Void
    let onClearSearch: () -> Void
    let onShareWithUser: (String) -> Void
    let onRemoveUser: (AclRule) -> Void
    let onUpdatePermissions: (AclRule, Bool, Bool, Bool) -> Void

    @State private var showAddUserSheet = false
    @State private var searchQuery = ""
    @State private var userToRemove: AclRule?
    @State private var userToEdit: AclRule?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerText
                addUserButton
                ownerCard
                sharedUsersContent
                relatedResourcesSection
            }
            .padding(.vertical)
        }
        .sheet(isPresented: $showAddUserSheet) {
            AddUserSheet(
                searchQuery: $searchQuery,
                searchedUsers: searchedUsers,
                isSearching: isSearchingUsers,
                onSearch: onSearchUsers,
                onClear: onClearSearch,
                onSelect: { user in
                    onShareWithUser(user.id)
                    showAddUserSheet = false
                    searchQuery = ""
                    onClearSearch()
                }
            )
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
                onSave: { canEdit, canShare, canManage in
                    onUpdatePermissions(acl, canEdit, canShare, canManage)
                }
            )
        }
    }

    private var headerText: some View {
        Text("Share board with a user, group or team")
            .font(.caption)
            .foregroundStyle(.secondary)
            .padding(.horizontal)
    }

    private var addUserButton: some View {
        Button {
            showAddUserSheet = true
        } label: {
            HStack {
                Image(systemName: "person.badge.plus")
                Text("Add user")
            }
            .frame(maxWidth: .infinity)
            .padding()
            .background(accent.opacity(0.15))
            .foregroundStyle(.tint)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
        .padding(.horizontal)
    }

    private var ownerCard: some View {
        HStack(spacing: 12) {
            userAvatar(name: board.owner.displayname ?? board.owner.uid, color: .green)
            VStack(alignment: .leading, spacing: 2) {
                Text(board.owner.displayname ?? board.owner.uid)
                    .font(.body)
                    .fontWeight(.medium)
                Text("Board owner")
                    .font(.caption)
                    .foregroundStyle(.tint)
            }
            Spacer()
        }
        .padding()
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)
    }

    @ViewBuilder
    private var sharedUsersContent: some View {
        if board.acl.isEmpty {
            Text("No shared users yet")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 32)
        } else {
            ForEach(Array(board.acl), id: \.id) { acl in
                sharedUserRow(acl: acl)
            }
        }
    }

    private func sharedUserRow(acl: AclRule) -> some View {
        HStack(spacing: 12) {
            userAvatar(name: acl.participant.displayname ?? acl.participant.uid, color: .blue)
            Text(acl.participant.displayname ?? acl.participant.uid)
                .font(.body)
            Spacer()
            HStack(spacing: 4) {
                Image(systemName: acl.permissionEdit ? "checkmark.circle.fill" : "xmark.circle")
                    .foregroundStyle(acl.permissionEdit ? .green : .secondary)
                    .font(.caption)
                Text("Edit")
                    .font(.caption)
            }
            Menu {
                Button {
                    userToEdit = acl
                } label: {
                    SwiftUI.Label("Edit permissions", systemImage: "pencil")
                }
                Button(role: .destructive) {
                    userToRemove = acl
                } label: {
                    SwiftUI.Label("Remove", systemImage: "trash")
                }
            } label: {
                Image(systemName: "ellipsis")
                    .foregroundStyle(.secondary)
                    .frame(width: 32, height: 32)
            }
        }
        .padding()
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)
    }

    private var relatedResourcesSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Related resources")
                .font(.headline)
                .padding(.horizontal)
            Text("Anything shared with the same group of people will show up here")
                .font(.caption)
                .foregroundStyle(.secondary)
                .padding(.horizontal)
        }
        .padding(.top, 24)
    }

    private func userAvatar(name: String, color: Color) -> some View {
        ZStack {
            Circle().fill(color).frame(width: 44, height: 44)
            Text(String(name.prefix(1)).uppercased())
                .font(.headline)
                .foregroundStyle(.white)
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
    let onSave: (Bool, Bool, Bool) -> Void

    @State private var canEdit: Bool
    @State private var canShare: Bool
    @State private var canManage: Bool

    init(acl: AclRule, onSave: @escaping (Bool, Bool, Bool) -> Void) {
        self.acl = acl
        self.onSave = onSave
        self._canEdit = State(initialValue: acl.permissionEdit)
        self._canShare = State(initialValue: acl.permissionShare)
        self._canManage = State(initialValue: acl.permissionManage)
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
                    Toggle("Can edit", isOn: $canEdit)
                    Toggle("Can share", isOn: $canShare)
                    Toggle("Can manage", isOn: $canManage)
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
                        onSave(canEdit, canShare, canManage)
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
    @Environment(\.appAccent) private var accent
    let board: Board
    let onCreateLabel: (String, String) -> Void
    let onUpdateLabel: (Int32, String, String) -> Void
    let onDeleteLabel: (Int32) -> Void

    @State private var showCreateSheet = false
    @State private var labelToEdit: ComposeApp.Label?
    @State private var labelToDelete: ComposeApp.Label?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerText
                if board.permissions.manage { createLabelButton }
                labelsContent
            }
            .padding(.vertical)
        }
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

    private var headerText: some View {
        Text(board.permissions.manage ? "Manage labels for this board" : "Labels for this board")
            .font(.caption)
            .foregroundStyle(.secondary)
            .padding(.horizontal)
    }

    private var createLabelButton: some View {
        Button {
            showCreateSheet = true
        } label: {
            HStack {
                Image(systemName: "plus")
                Text("Create label")
            }
            .frame(maxWidth: .infinity)
            .padding()
            .background(accent.opacity(0.15))
            .foregroundStyle(.tint)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
        .padding(.horizontal)
    }

    @ViewBuilder
    private var labelsContent: some View {
        if board.labels.isEmpty {
            emptyLabelsState
        } else {
            ForEach(Array(board.labels), id: \.id) { label in
                labelRow(label: label)
            }
        }
    }

    private var emptyLabelsState: some View {
        VStack(spacing: 12) {
            Image(systemName: "tag")
                .font(.system(size: 48))
                .foregroundStyle(.secondary.opacity(0.5))
            Text("No labels yet")
                .foregroundStyle(.secondary)
            Text("Create labels to organize your cards")
                .font(.caption)
                .foregroundStyle(.secondary.opacity(0.7))
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 32)
    }

    private func labelRow(label: ComposeApp.Label) -> some View {
        HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 8)
                    .fill(Color(hex: label.color).opacity(0.2))
                    .frame(width: 40, height: 40)
                Image(systemName: "tag.fill")
                    .foregroundStyle(Color(hex: label.color))
            }
            Text(label.title)
                .font(.body)
            Spacer()
            if board.permissions.manage {
                Button {
                    labelToEdit = label
                } label: {
                    Image(systemName: "pencil").foregroundStyle(.secondary)
                }
                Button {
                    labelToDelete = label
                } label: {
                    Image(systemName: "trash").foregroundStyle(.red.opacity(0.7))
                }
            }
        }
        .padding()
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)
    }
}

// MARK: - Label Editor Sheet

struct LabelEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    let label: ComposeApp.Label?
    let onSave: (String, String) -> Void

    @State private var title: String
    @State private var selectedColor: String

    private let predefinedColors = [
        "31CC7C", // Green
        "317CCC", // Blue
        "FF7A66", // Red/Coral
        "F1DB50", // Yellow
        "7C31CC", // Purple
        "CC317C", // Pink
        "31CCC7", // Cyan
        "CC7C31", // Orange
        "808080", // Gray
        "000000"  // Black
    ]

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
                        ForEach(predefinedColors, id: \.self) { colorHex in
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
                        Text(title.isEmpty ? "Label preview" : title)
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
                        .foregroundStyle(colorHex == "000000" ? .white : .white)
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
    let activities: [Activity]
    let isLoading: Bool

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Recent activity")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.horizontal)

                if isLoading {
                    loadingState
                } else if activities.isEmpty {
                    emptyActivityState
                } else {
                    ForEach(activities, id: \.activityId) { activity in
                        activityRow(activity: activity)
                    }
                }
            }
            .padding(.vertical)
        }
    }

    private var loadingState: some View {
        HStack {
            Spacer()
            ProgressView()
            Spacer()
        }
        .padding(.vertical, 32)
    }

    private var emptyActivityState: some View {
        VStack(spacing: 12) {
            Image(systemName: "clock.arrow.circlepath")
                .font(.system(size: 48))
                .foregroundStyle(.secondary.opacity(0.5))
            Text("No activity yet")
                .foregroundStyle(.secondary)
            Text("Board activity will appear here")
                .font(.caption)
                .foregroundStyle(.secondary.opacity(0.7))
        }
        .frame(maxWidth: .infinity)
        .padding()
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)
    }

    private func activityRow(activity: Activity) -> some View {
        HStack(alignment: .top, spacing: 12) {
            // User avatar
            ZStack {
                Circle()
                    .fill(accent.opacity(0.2))
                    .frame(width: 40, height: 40)
                Text(String(activity.user.prefix(2)).uppercased())
                    .font(.caption)
                    .fontWeight(.bold)
                    .foregroundStyle(.tint)
            }

            VStack(alignment: .leading, spacing: 4) {
                // Activity subject
                Text(activity.subject)
                    .font(.subheadline)
                    .lineLimit(3)

                // User and timestamp
                HStack(spacing: 8) {
                    Text(activity.user)
                        .font(.caption)
                        .foregroundStyle(.tint)
                        .fontWeight(.medium)
                    Text(formatActivityDate(activity.datetime))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                // Object name if available
                if !activity.objectName.isEmpty {
                    Text(activity.objectName)
                        .font(.caption)
                        .foregroundStyle(.secondary.opacity(0.7))
                        .lineLimit(1)
                }
            }

            Spacer()
        }
        .padding()
        .background(Color(.systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal)
    }

    private func formatActivityDate(_ isoDateTime: String) -> String {
        // Simple date formatting from ISO-8601
        // Format: 2024-01-15T10:30:00+00:00
        let dateTime = isoDateTime
            .replacingOccurrences(of: "Z", with: "")
            .components(separatedBy: "+").first ?? isoDateTime
        let parts = dateTime.components(separatedBy: "T")
        if parts.count == 2 {
            let date = parts[0]
            let timeParts = parts[1].components(separatedBy: ":")
            if timeParts.count >= 2 {
                return "\(date) \(timeParts[0]):\(timeParts[1])"
            }
        }
        return isoDateTime
    }
}
