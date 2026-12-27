import SwiftUI
import ComposeApp

/// The places the photos of a trip can come from.
struct ImportSources: View {
    let onChoose: (ImportStep) -> Void

    var body: some View {
        MistGroup(radius: MistScheme.photoCardRadius) {
            row(
                "From a Photos album", "The stops come from your photos", "photo.stack", .sky, "tb_import_albums",
                .albums
            )
            row(
                "From a folder in Files", "The photos stay where they are", "folder", .sage, "tb_import_folders",
                .folders
            )
            row(
                "From Immich", "An album or a range of dates", "photo.on.rectangle.angled", .lilac, "tb_import_immich",
                .immich, isLast: true
            )
        }
    }

    private func row(
        _ title: LocalizedStringResource, _ hint: LocalizedStringResource, _ icon: String, _ accent: MistAccent,
        _ identifier: String, _ step: ImportStep, isLast: Bool = false
    ) -> some View {
        MistRow(
            title: String(localized: title), subtitle: String(localized: hint), systemImage: icon, accent: accent,
            isLast: isLast, action: { onChoose(step) }
        ) { MistDisclosure() }
            .accessibilityIdentifier(identifier)
    }
}

/// Brings photos into the trip with `tripId`, or into a new one made as `draft`. The photos stay where they are.
struct TripImportSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let tripId: String?
    let draft: TripDraft
    /// With the id of the trip.
    let onDone: (String) -> Void
    @StateObject private var model: TripImportModel
    @State private var isChoosingDates = false

    init(tripId: String?, draft: TripDraft, initialStep: ImportStep?, onDone: @escaping (String) -> Void) {
        self.tripId = tripId
        self.draft = draft
        self.onDone = onDone
        _model = StateObject(wrappedValue: TripImportModel(step: initialStep))
    }

    private var state: TripImportUiState { model.state }

    private func bring(_ source: PhotoSource) { model.viewModel.import(source: source, tripId: tripId, draft: draft) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if let error = state.error { failure(error.localized) }
                    if state.isImporting {
                        ProgressBanner(
                            title: String(localized: "Adding the photos. With many of them it can take a while.")
                        )
                            .padding(.horizontal, MistScheme.pad)
                    } else if state.isLoading {
                        ProgressView().controlSize(.large).padding(.vertical, 60)
                    } else {
                        choices
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .background { MistBackground() }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if state.step != nil && !state.isImporting {
                    ToolbarItem(placement: .cancellationAction) {
                        Button { if !model.viewModel.back() { dismiss() } } label: { Image(systemName: "chevron.left") }
                            .accessibilityLabel("Back")
                    }
                } else {
                    SheetCloseItem { dismiss() }
                }
            }
        }
        // An import goes on without its sheet, and if it fails it is told somewhere else.
        .onAppear { model.viewModel.sheetShown() }
        .onDisappear { model.viewModel.sheetGone() }
        .onChange(of: model.doneTripId) { _, id in
            guard let id else { return }
            dismiss()
            onDone(id)
        }
        .sheet(isPresented: $isChoosingDates) {
            DateRangeSheet { bring(PhotoSourceImmichDates(from: $0, to: $1)) }
        }
    }

    private var title: String {
        if let folder = state.folder { return folder.name }
        switch state.step {
        case .albums: return String(localized: "From a Photos album")
        case .folders: return String(localized: "From a folder in Files")
        case .immich: return String(localized: "From Immich")
        default: return String(localized: "Add photos")
        }
    }

    private func failure(_ text: String) -> some View {
        VStack(spacing: 8) {
            Text(text)
                .font(.subheadline)
                .foregroundStyle(MistScheme.current(colorScheme).error)
                .multilineTextAlignment(.center)
            if state.step != nil && !state.isImporting {
                Button("Try again") { model.viewModel.retry() }.font(.subheadline.weight(.semibold))
            }
        }
        .padding(.horizontal, MistScheme.pad + 8)
    }

    @ViewBuilder
    private var choices: some View {
        switch state.step {
        case .albums:
            list(state.albums, id: \.name, empty: "There are no albums") { album, isLast in
                row(album.name, photos(album.count), "photo.stack", isLast, "tb_album_\(album.name)") {
                    bring(PhotoSourceAlbum(name: album.name))
                }
            }
        case .folders:
            if let folder = state.folder {
                VStack(spacing: 0) {
                    main("Use this folder") { bring(PhotoSourceFolder(folder: folder)) }
                        .accessibilityIdentifier("tb_use_folder")
                    MistGroupFooter(String(localized: "With the photos of the folders inside it."))
                }
            }
            list(state.folders, id: \.fileId, empty: "There are no folders in here") { folder, isLast in
                row(folder.name, nil, "folder", isLast, "tb_folder_\(folder.name)") {
                    model.viewModel.openFolder(folder: folder)
                }
            }
        case .immich:
            if state.isImmichConnected {
                main("Choose by dates") { isChoosingDates = true }
                list(state.immichAlbums, id: \.id, empty: "There are no albums") { album, isLast in
                    let hint = [photos(album.assetCount), TripDate.rangeText(album.startDate, album.endDate)]
                        .compactMap { $0 }.joined(separator: " · ")
                    row(album.name, hint, "photo.stack", isLast, "tb_immich_\(album.id)") {
                        bring(PhotoSourceImmich(album: album))
                    }
                }
            } else {
                Text("Immich isn't connected. You can connect it in the settings of Tripbook, in the web.")
                    .foregroundStyle(MistScheme.current(colorScheme).label)
                    .padding(.horizontal, MistScheme.pad + 8)
            }
        default:
            ImportSources { model.viewModel.choose(step: $0) }
        }
    }

    private func photos(_ count: Int32) -> String { String(localized: "\(Int(count)) photos") }

    private func main(_ title: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(title).font(.headline).frame(maxWidth: .infinity) }
            .buttonStyle(.glassProminent)
            .controlSize(.large)
            .padding(.horizontal, MistScheme.pad)
    }

    @ViewBuilder
    private func list<Item, ID: Hashable, Row: View>(
        _ items: [Item], id: KeyPath<Item, ID>, empty: LocalizedStringKey,
        @ViewBuilder row: @escaping (Item, Bool) -> Row
    ) -> some View {
        if items.isEmpty {
            Text(empty)
                .foregroundStyle(MistScheme.current(colorScheme).secondary)
                .padding(.vertical, 40)
        } else {
            MistGroup(radius: MistScheme.photoCardRadius) {
                LazyVStack(spacing: 0) {
                    ForEach(items, id: id) { item in
                        row(item, item[keyPath: id] == items.last?[keyPath: id])
                    }
                }
            }
        }
    }

    private func row(
        _ title: String, _ hint: String?, _ icon: String, _ isLast: Bool, _ identifier: String,
        action: @escaping () -> Void
    ) -> some View {
        MistRow(title: title, subtitle: hint, systemImage: icon, accent: .sky, isLast: isLast, action: action) {
            MistDisclosure()
        }
        .accessibilityIdentifier(identifier)
    }
}

/// Two days to choose the photos between.
private struct DateRangeSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onChoose: (String, String) -> Void
    @State private var start: String? = TripDate.string(Date())
    @State private var end: String? = TripDate.string(Date())

    var body: some View {
        NavigationStack {
            ScrollView {
                MistGroup(radius: MistScheme.photoCardRadius) { DateRangeRows(start: $start, end: $end) }
                    .padding(.top, 8)
            }
            .background { MistBackground() }
            .navigationTitle("Choose by dates")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                SheetCloseItem { dismiss() }
                SheetSaveItem(
                    label: "Use these dates", isEnabled: start != nil && end != nil, identifier: "tb_use_dates"
                ) {
                    if let start, let end { onChoose(start, end) }
                    dismiss()
                }
            }
        }
        .presentationDetents([.medium])
    }
}
