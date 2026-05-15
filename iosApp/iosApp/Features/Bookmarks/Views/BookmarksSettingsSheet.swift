import SwiftUI
import ComposeApp

/// Settings sheet for the Bookmarks feature.
///
/// Currently exposes:
/// - Default view (list / grid) — persisted via the Kotlin ViewModel
/// - Default sort — persisted via the Kotlin ViewModel
/// - About section
///
/// Mirrors the structure of `NewsSettingsSheet`.
struct BookmarksSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var viewModel: BookmarksViewModelWrapper

    var body: some View {
        NavigationStack {
            Form {
                displaySection
                sortingSection
                aboutSection
            }
            .navigationTitle("Bookmarks Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        dismiss()
                    }
                    .foregroundStyle(Color.nextcloudBlue)
                }
            }
        }
    }

    // MARK: - Display

    private var displaySection: some View {
        Section {
            Picker(selection: Binding(
                get: { viewModel.isGridView ? "grid" : "list" },
                set: { newValue in
                    let wantGrid = (newValue == "grid")
                    if wantGrid != viewModel.isGridView {
                        viewModel.toggleViewMode()
                    }
                }
            )) {
                SwiftUI.Label("List", systemImage: "list.bullet").tag("list")
                SwiftUI.Label("Grid", systemImage: "square.grid.2x2").tag("grid")
            } label: {
                SwiftUI.Label("Default view", systemImage: "rectangle.grid.2x2")
            }
        } header: {
            SwiftUI.Label("Display", systemImage: "eye")
        } footer: {
            Text("How bookmarks are laid out by default.")
        }
    }

    // MARK: - Sorting

    private var sortingSection: some View {
        Section {
            Picker(selection: Binding(
                get: { viewModel.sortBy },
                set: { viewModel.changeSortBy($0) }
            )) {
                ForEach(BookmarkSortOption.allCases, id: \.self) { option in
                    Text(option.displayName).tag(option)
                }
            } label: {
                SwiftUI.Label("Sort by", systemImage: "arrow.up.arrow.down")
            }
        } header: {
            SwiftUI.Label("Sorting", systemImage: "arrow.up.arrow.down.square")
        } footer: {
            Text("Default ordering applied to your bookmarks list.")
        }
    }

    // MARK: - About

    private var aboutSection: some View {
        Section {
            HStack {
                Text("Version")
                Spacer()
                Text("1.0.0")
                    .foregroundStyle(.secondary)
            }

            Link(destination: URL(string: "https://apps.nextcloud.com/apps/bookmarks")!) {
                HStack {
                    Text("Nextcloud Bookmarks")
                    Spacer()
                    Image(systemName: "arrow.up.right.square")
                        .foregroundStyle(.secondary)
                }
            }
            .foregroundStyle(.primary)
        } header: {
            SwiftUI.Label("About", systemImage: "info.circle")
        }
    }
}
