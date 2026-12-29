import SwiftUI
import ComposeApp

/// The public link of a trip and what is seen with it.
struct TripShareSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    let tripId: String
    let tripName: String
    /// The server knows where the user lives, and leaves it out of what is shared.
    let isHomeSet: Bool
    @StateObject private var model: TripShareModel
    @State private var isAskingToRenew = false
    @State private var isAskingToStop = false

    init(tripId: String, tripName: String, isHomeSet: Bool) {
        self.tripId = tripId
        self.tripName = tripName
        self.isHomeSet = isHomeSet
        _model = StateObject(wrappedValue: TripShareModel(tripId: tripId))
    }

    var body: some View {
        let state = model.state
        let s = MistScheme.current(colorScheme)
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    VStack(spacing: 8) {
                        Text("Whoever has the link can see the trip, without an account.")
                            .foregroundStyle(s.secondary)
                        // The server leaves out what is near home, but only if it knows where home is.
                        Group {
                            if isHomeSet {
                                Text("What is less than 1 km from your home is not seen.").foregroundStyle(s.secondary)
                            } else {
                                Text("You have not said where your home is, so what is near it will be seen too.")
                                    .foregroundStyle(s.error)
                            }
                        }
                        .accessibilityIdentifier("tb_share_home")
                    }
                    .font(.subheadline)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, MistScheme.pad + 8)
                    if let error = state.error {
                        Text(error.localized).font(.subheadline).foregroundStyle(s.error)
                    }
                    if state.isLoading {
                        ProgressView().controlSize(.large).padding(40)
                    } else if let share = state.share {
                        link(share.url)
                        options(share)
                        Button { isAskingToRenew = true } label: {
                            Text("New link").frame(minHeight: 44).padding(.horizontal, 16).contentShape(Rectangle())
                        }
                        .accessibilityIdentifier("tb_share_renew")
                        Button(role: .destructive) { isAskingToStop = true } label: {
                            Text("Stop sharing").frame(minHeight: 44).padding(.horizontal, 16).contentShape(Rectangle())
                        }
                        .accessibilityIdentifier("tb_share_stop")
                    } else if !state.isKnown {
                        // Without an answer nobody knows whether it has a link already.
                        Button("Try again") { model.viewModel.open(tripId: tripId) }
                            .font(.headline)
                            .accessibilityIdentifier("tb_share_retry")
                    } else {
                        Button { model.viewModel.createLink() } label: {
                            Text("Create a link").font(.headline).frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.glassProminent)
                        .controlSize(.large)
                        .padding(.horizontal, MistScheme.pad)
                        .accessibilityIdentifier("tb_share_create")
                    }
                }
                .disabled(state.isSaving)
                .padding(.top, 8)
                .padding(.bottom, 32)
            }
            .background { MistBackground() }
            .navigationTitle("Share trip")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
        }
        .presentationDetents([.medium, .large])
        // Both leave without the trip whoever has the link of now.
        .alert("Make another link?", isPresented: $isAskingToRenew) {
            Button("Cancel", role: .cancel) { }
            Button("New link", role: .destructive) { model.viewModel.renewLink() }
        } message: {
            Text("The one there is now will stop working for whoever has it.")
        }
        .alert("Stop sharing?", isPresented: $isAskingToStop) {
            Button("Cancel", role: .cancel) { }
            Button("Stop sharing", role: .destructive) { model.viewModel.stopSharing() }
        } message: {
            Text("Whoever has the link will no longer see the trip.")
        }
    }

    private func link(_ url: String) -> some View {
        MistGroup(radius: MistScheme.photoCardRadius) {
            VStack(spacing: 14) {
                Text(verbatim: url)
                    .font(.callout)
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityIdentifier("tb_share_url")
                // As tall as each other: in some languages only one of them needs two lines.
                HStack(spacing: 10) {
                    if let address = URL(string: url) {
                        ShareLink(item: address, subject: Text(tripName)) {
                            SwiftUI.Label("Share", systemImage: "square.and.arrow.up")
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                    }
                    Button { URLUtils.copyToClipboard(url) } label: {
                        SwiftUI.Label("Copy link", systemImage: "doc.on.doc")
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                    .buttonStyle(.bordered)
                }
                .fixedSize(horizontal: false, vertical: true)
                .buttonBorderShape(.capsule)
                .controlSize(.large)
                .font(.subheadline.weight(.semibold))
                Button { URLUtils.open(url) } label: {
                    SwiftUI.Label("Open the link", systemImage: "arrow.up.forward.square")
                }
                .font(.subheadline.weight(.semibold))
                .accessibilityIdentifier("tb_share_open")
            }
            .padding(16)
        }
    }

    private func options(_ share: TripShare) -> some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "What is seen"))
            MistGroup(radius: MistScheme.photoCardRadius) {
                option(String(localized: "Map"), "map", .sage, share.showMap) { change(share, map: $0) }
                option(String(localized: "Figures"), "number", .sky, share.showFigures) { change(share, figures: $0) }
                option(String(localized: "Day by day"), "calendar", .coral, share.showDays) { change(share, days: $0) }
                option(TripbookText.notes, "note.text", .gold, share.showNotes) { change(share, notes: $0) }
                option(String(localized: "Photos"), "photo", .lilac, share.showPhotos, isLast: true) {
                    change(share, photos: $0)
                }
            }
        }
    }

    private func option(
        _ title: String, _ icon: String, _ accent: MistAccent, _ isOn: Bool, isLast: Bool = false,
        onChange: @escaping (Bool) -> Void
    ) -> some View {
        MistToggleRow(
            title: title, systemImage: icon, accent: accent, isLast: isLast, isOn: Binding(get: { isOn }, set: onChange)
        )
    }

    private func change(
        _ share: TripShare, map: Bool? = nil, figures: Bool? = nil, days: Bool? = nil, notes: Bool? = nil,
        photos: Bool? = nil
    ) {
        model.viewModel.setOptions(share: TripShare(
            url: share.url,
            showMap: map ?? share.showMap,
            showFigures: figures ?? share.showFigures,
            showDays: days ?? share.showDays,
            showNotes: notes ?? share.showNotes,
            showPhotos: photos ?? share.showPhotos
        ))
    }
}
