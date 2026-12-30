import SwiftUI
import ComposeApp

/// What is still to be visited, with the photos of some of the places: they take turns, and can be moved with the finger.
/// A tap opens the one in view.
struct NextAdventuresCard: View {
    let places: [PlaceItem]
    let plannedCount: Int
    let images: ImageAccess?
    let onOpen: (String) -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var isReadAloud
    @State private var visibleId: String?
    @State private var isTouched = false
    @ScaledMetric(relativeTo: .title2) private var height: CGFloat = 150

    /// Everything that starts the wait for the next one again.
    private struct Turn: Equatable {
        let visibleId: String?
        let count: Int
        let isMoving: Bool
    }

    private var position: Int { places.firstIndex { $0.id == visibleId } ?? 0 }

    var body: some View {
        ScrollView(.horizontal) {
            LazyHStack(spacing: 0) {
                ForEach(places) { item in
                    Button { onOpen(item.id) } label: {
                        PlaceImage(
                            photo: item.cover, images: images, style: item.category.style, size: .large, glyphSize: 64
                        )
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(item.place.name)
                    .containerRelativeFrame(.horizontal)
                }
            }
            .scrollTargetLayout()
        }
        .scrollTargetBehavior(.paging)
        .scrollPosition(id: $visibleId)
        .scrollIndicators(.hidden)
        .onScrollPhaseChange { _, phase in isTouched = phase == .tracking || phase == .interacting }
        .accessibilityIdentifier("tb_next_adventures")
        // It stays while the photos go by: what is written would cross over itself.
        .overlay { MistScheme.titleScrim.allowsHitTesting(false) }
        .overlay(alignment: .bottom) { title.allowsHitTesting(false) }
        .frame(height: height)
        .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous))
        .task(id: Turn(visibleId: visibleId, count: places.count, isMoving: !isTouched && !reduceMotion && !isReadAloud)) {
            await takeTurn()
        }
    }

    /// Goes on to the next one after a while, and after the last one to the first. Not with a finger on it, nor for who
    /// has asked for less motion or has the screen read aloud: they move it themselves.
    private func takeTurn() async {
        guard places.count > 1, !isTouched, !reduceMotion, !isReadAloud else { return }
        do { try await Task.sleep(for: .seconds(6)) } catch { return }
        withAnimation(.easeInOut(duration: 0.6)) { visibleId = places[(position + 1) % places.count].id }
    }

    private var title: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 12) {
                Text("Your next adventures")
                    .font(.title2.bold())
                Spacer(minLength: 0)
                if places.count > 1 { dots }
            }
            HStack(alignment: .lastTextBaseline, spacing: 12) {
                Text("\(plannedCount) places to visit")
                    .font(.subheadline)
                Spacer(minLength: 0)
                Text(places.isEmpty ? "" : places[position].place.name)
                    .font(.footnote)
                    .lineLimit(1)
                    // The photo is already read with it.
                    .accessibilityHidden(true)
            }
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 20)
        .padding(.bottom, 14)
    }

    private var dots: some View {
        HStack(spacing: 6) {
            ForEach(places.indices, id: \.self) { index in
                Circle()
                    .fill(.white.opacity(index == position ? 1 : 0.5))
                    .frame(width: 6, height: 6)
            }
        }
        .accessibilityHidden(true)
    }
}
