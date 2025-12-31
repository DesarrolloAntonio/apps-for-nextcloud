import SwiftUI
import ComposeApp

// MARK: - Selectable Label Chip

struct SelectableLabelChip: View {
    let label: ComposeApp.Label
    let showRemoveIcon: Bool
    let onRemove: () -> Void

    var body: some View {
        Button {
            onRemove()
        } label: {
            HStack(spacing: 4) {
                Text(label.title)
                    .font(.caption)
                    .fontWeight(.medium)

                if showRemoveIcon {
                    Image(systemName: "xmark")
                        .font(.system(size: 10, weight: .bold))
                }
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(Capsule().fill(Color(hex: label.color)))
        }
    }
}

// MARK: - Selectable User Chip

struct SelectableUserChip: View {
    let user: Owner
    let showRemoveIcon: Bool
    let onRemove: () -> Void

    private var userColor: Color {
        generateUserColor(user.uid)
    }

    var body: some View {
        Button {
            onRemove()
        } label: {
            HStack(spacing: 6) {
                Text(String((user.displayname ?? user.uid).prefix(1)).uppercased())
                    .font(.caption.bold())
                    .foregroundStyle(.white)
                    .frame(width: 24, height: 24)
                    .background(Circle().fill(userColor))

                Text(user.displayname ?? user.uid)
                    .font(.caption)
                    .foregroundStyle(.primary)

                if showRemoveIcon {
                    Image(systemName: "xmark")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(.secondary)
                }
            }
            .padding(.trailing, 10)
            .padding(.leading, 4)
            .padding(.vertical, 4)
            .background(Capsule().fill(userColor.opacity(0.15)))
            .overlay(Capsule().stroke(userColor.opacity(0.3), lineWidth: 1))
        }
    }

    private func generateUserColor(_ username: String) -> Color {
        let colors: [Color] = [
            Color(red: 0.91, green: 0.12, blue: 0.39),
            Color(red: 0.61, green: 0.15, blue: 0.69),
            Color(red: 0.40, green: 0.23, blue: 0.72),
            Color(red: 0.25, green: 0.32, blue: 0.71),
            Color(red: 0.13, green: 0.59, blue: 0.95),
            Color(red: 0.00, green: 0.74, blue: 0.83),
            Color(red: 0.00, green: 0.59, blue: 0.53),
            Color(red: 0.30, green: 0.69, blue: 0.31),
            Color(red: 0.55, green: 0.76, blue: 0.29),
            Color(red: 1.00, green: 0.60, blue: 0.00),
            Color(red: 1.00, green: 0.34, blue: 0.13),
            Color(red: 0.47, green: 0.33, blue: 0.28),
            Color(red: 0.38, green: 0.49, blue: 0.55)
        ]

        let hash = abs(username.hashValue)
        let index = hash % colors.count
        return colors[index]
    }
}
