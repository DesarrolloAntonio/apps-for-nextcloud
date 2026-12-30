import SwiftUI
import UniformTypeIdentifiers
import ComposeApp

/// The text of a GPX file, for the panel of the system that asks where to keep it.
private struct GpxDocument: FileDocument {
    static let readableContentTypes: [UTType] = [.gpx]
    let text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        text = configuration.file.regularFileContents.flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

private extension UTType {
    /// iOS does not know it on its own.
    static let gpx = UTType(filenameExtension: "gpx", conformingTo: .xml) ?? .xml
}

extension View {
    /// Asks where to keep the file of a trip once there is one, and for a file to bring stops from.
    func gpxFiles(isImporting: Binding<Bool>, tripId: String, model: TripbookViewModelWrapper) -> some View {
        modifier(GpxFiles(isImporting: isImporting, tripId: tripId, model: model))
    }
}

private struct GpxFiles: ViewModifier {
    @Binding var isImporting: Bool
    let tripId: String
    @ObservedObject var model: TripbookViewModelWrapper

    /// What the server takes.
    private static let maxBytes = 2_000_000

    func body(content: Content) -> some View {
        let file = model.state.gpx
        content
            .fileExporter(
                isPresented: Binding(get: { file != nil }, set: { _ in }),
                document: file.map { GpxDocument(text: $0.text) }, contentTypes: [.gpx], defaultFilename: file?.name
            ) { result in
                if case .success = result { model.viewModel.gpxKept(isSaved: true) }
                else { model.viewModel.gpxKept(isSaved: false) }
            } onCancellation: {
                model.viewModel.gpxKept(isSaved: nil)
            }
            // On something else: two of these panels on the same view, and only one of them opens.
            .background {
                Color.clear.fileImporter(isPresented: $isImporting, allowedContentTypes: [.gpx, .xml, .item]) { result in
                    guard case .success(let url) = result else { return }
                    model.viewModel.importGpx(tripId: tripId, xml: Self.text(of: url))
                }
            }
    }

    private static func text(of url: URL) -> String? {
        let isOpen = url.startAccessingSecurityScopedResource()
        defer { if isOpen { url.stopAccessingSecurityScopedResource() } }
        guard let handle = try? FileHandle(forReadingFrom: url) else { return nil }
        defer { try? handle.close() }
        // Whatever is chosen does not go whole into the memory: a little more than fits is enough to know.
        guard let data = try? handle.read(upToCount: maxBytes * 4) else { return nil }
        return String(data: data, encoding: .utf8)
    }
}
