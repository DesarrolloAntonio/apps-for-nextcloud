import SwiftUI
import ComposeApp

// MARK: - Renombrar un feed

/// Hoja de renombrado de un feed.
///
/// El título es del cliente: el servidor guarda el que le pongas y no vuelve a pisarlo con el del
/// RSS. Espejo del `RenameFeedDialog` de Android.
struct FeedRenameSheet: View {
    let feed: NewsFeed
    let onCancel: () -> Void
    let onConfirm: (String) -> Void

    @State private var title: String = ""
    @FocusState private var campoEnfocado: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Feed name", text: $title)
                        .focused($campoEnfocado)
                        .submitLabel(.done)
                        .onSubmit { if puedeGuardar { onConfirm(title.trimmed) } }
                }
            }
            .navigationTitle("Rename feed")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { onConfirm(title.trimmed) }
                        .disabled(!puedeGuardar)
                }
            }
        }
        .onAppear {
            title = feed.title
            campoEnfocado = true
        }
    }

    private var puedeGuardar: Bool {
        !title.trimmed.isEmpty && title.trimmed != feed.title
    }
}

// MARK: - Mover un feed de carpeta

/// Hoja de «mover a carpeta». Espejo del `MoveFeedDialog` de Android.
struct FeedMoveSheet: View {
    let feed: NewsFeed
    let folders: [NewsFolder]
    let onCancel: () -> Void
    /// `nil` = raíz.
    let onConfirm: (Int64?) -> Void

    @State private var seleccionada: Int64?

    /// En la API de News la raíz es `folderId == 0`, no `nil`; se enseña como «No folder».
    private var actual: Int64? {
        guard let id = feed.folderId?.int64Value, id != 0 else { return nil }
        return id
    }

    var body: some View {
        NavigationStack {
            List {
                if folders.isEmpty {
                    Text("You don't have any folders yet. Create one first.")
                        .foregroundStyle(.secondary)
                } else {
                    fila(titulo: "No folder", id: nil)
                    ForEach(folders, id: \.id) { folder in
                        fila(titulo: folder.name, id: folder.id)
                    }
                }
            }
            .navigationTitle("Move feed")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { onCancel() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Move") { onConfirm(seleccionada) }
                        .disabled(folders.isEmpty || seleccionada == actual)
                }
            }
        }
        .onAppear { seleccionada = actual }
    }

    @ViewBuilder
    private func fila(titulo: String, id: Int64?) -> some View {
        Button {
            seleccionada = id
        } label: {
            HStack {
                Text(titulo)
                    .foregroundStyle(.primary)
                Spacer()
                if seleccionada == id {
                    Image(systemName: "checkmark")
                        .foregroundStyle(.tint)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
