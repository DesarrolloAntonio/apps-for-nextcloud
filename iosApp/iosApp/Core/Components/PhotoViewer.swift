import SwiftUI

/// Several photos on the whole screen, one by one. Each one can be made bigger with two fingers.
///
/// The one in front is followed by its id: with its place among the others, a change in the list would put another one
/// under the menu.
struct PhotoViewer<Photo: Identifiable, Page: View, Actions: View>: View {
    let photos: [Photo]
    /// What is said under the photo: who made it, when.
    let caption: (Photo) -> String?
    @ViewBuilder let page: (Photo) -> Page
    /// The entries of the ⋯ menu for a photo.
    @ViewBuilder let actions: (Photo) -> Actions

    @Environment(\.dismiss) private var dismiss
    @State private var currentId: Photo.ID?

    init(
        photos: [Photo],
        initialId: Photo.ID,
        caption: @escaping (Photo) -> String?,
        @ViewBuilder page: @escaping (Photo) -> Page,
        @ViewBuilder actions: @escaping (Photo) -> Actions
    ) {
        self.photos = photos
        self.caption = caption
        self.page = page
        self.actions = actions
        _currentId = State(initialValue: photos.contains { $0.id == initialId } ? initialId : photos.first?.id)
    }

    private var index: Int? { photos.firstIndex { $0.id == currentId } }

    var body: some View {
        let index = self.index
        NavigationStack {
            ScrollView(.horizontal) {
                LazyHStack(spacing: 0) {
                    ForEach(photos) { photo in
                        ZoomableView { page(photo) }
                            .containerRelativeFrame([.horizontal, .vertical])
                    }
                }
                .scrollTargetLayout()
            }
            .scrollTargetBehavior(.paging)
            .scrollPosition(id: $currentId)
            .scrollIndicators(.hidden)
            // On black it is seen as a lighter band behind the bar.
            .scrollEdgeEffectHidden(true)
            .ignoresSafeArea()
            .background(MistScheme.photoBackdrop.ignoresSafeArea())
            .overlay(alignment: .bottom) { if let index { captionLine(photos[index]) } }
            .navigationTitle(index.map { title($0) } ?? "")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel("Close")
                }
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        if let index { actions(photos[index]) }
                    } label: {
                        Image(systemName: "ellipsis")
                    }
                    .accessibilityLabel("More options")
                    .accessibilityIdentifier("tb_photo_menu")
                }
            }
        }
        // Around a photo it is always dark, whatever the theme.
        .environment(\.colorScheme, .dark)
        .onChange(of: photos.map(\.id)) { before, now in
            guard !now.isEmpty else { return dismiss() }
            // The one in front has been deleted, or hidden: the one that takes its place.
            guard let currentId, !now.contains(currentId), let place = before.firstIndex(of: currentId) else { return }
            self.currentId = now[min(place, now.count - 1)]
        }
    }

    private func title(_ index: Int) -> String {
        photos.count > 1 ? String(localized: "\(index + 1) of \(photos.count)") : ""
    }

    @ViewBuilder
    private func captionLine(_ photo: Photo) -> some View {
        if let text = caption(photo), !text.isEmpty {
            Text(text)
                .font(.footnote)
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 20)
                .padding(.vertical, 12)
                .background(MistScheme.photoControl.ignoresSafeArea())
        }
    }
}

/// Zooms its content with two fingers or with two taps. SwiftUI has no scroll that does it.
private struct ZoomableView<Content: View>: UIViewRepresentable {
    @ViewBuilder let content: () -> Content

    func makeCoordinator() -> Coordinator { Coordinator(host: UIHostingController(rootView: content())) }

    func makeUIView(context: Context) -> UIScrollView {
        let scroll = UIScrollView()
        scroll.delegate = context.coordinator
        scroll.maximumZoomScale = 5
        scroll.showsHorizontalScrollIndicator = false
        scroll.showsVerticalScrollIndicator = false
        scroll.contentInsetAdjustmentBehavior = .never
        scroll.backgroundColor = .clear
        let view = context.coordinator.host.view!
        view.backgroundColor = .clear
        view.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(view)
        NSLayoutConstraint.activate([
            view.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor),
            view.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor),
            view.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor),
            view.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            view.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor),
            view.heightAnchor.constraint(equalTo: scroll.frameLayoutGuide.heightAnchor)
        ])
        let twice = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tappedTwice))
        twice.numberOfTapsRequired = 2
        scroll.addGestureRecognizer(twice)
        return scroll
    }

    func updateUIView(_ scroll: UIScrollView, context: Context) {
        context.coordinator.host.rootView = content()
    }

    final class Coordinator: NSObject, UIScrollViewDelegate {
        let host: UIHostingController<Content>
        init(host: UIHostingController<Content>) { self.host = host }

        func viewForZooming(in scrollView: UIScrollView) -> UIView? { host.view }

        @objc func tappedTwice(_ gesture: UITapGestureRecognizer) {
            guard let scroll = gesture.view as? UIScrollView else { return }
            guard scroll.zoomScale == 1 else { return scroll.setZoomScale(1, animated: true) }
            let point = gesture.location(in: host.view)
            let size = CGSize(width: scroll.bounds.width / 2.5, height: scroll.bounds.height / 2.5)
            scroll.zoom(
                to: CGRect(
                    x: point.x - size.width / 2, y: point.y - size.height / 2, width: size.width, height: size.height
                ),
                animated: true
            )
        }
    }
}
