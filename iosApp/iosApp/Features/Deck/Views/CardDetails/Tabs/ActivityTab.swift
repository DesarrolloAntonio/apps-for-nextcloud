import SwiftUI
import ComposeApp

struct ActivityTab: View {
    let activities: [ComposeApp.Activity]
    let isLoading: Bool

    var body: some View {
        Group {
            if isLoading {
                SwiftUI.ProgressView("Loading activity...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if activities.isEmpty {
                ContentUnavailableView(
                    "No Activity",
                    systemImage: "clock",
                    description: Text("No activity recorded for this card")
                )
            } else {
                ScrollView {
                    LazyVStack(spacing: 8) {
                        ForEach(activities, id: \.activityId) { activity in
                            ActivityRow(activity: activity)
                        }
                    }
                    .padding()
                }
            }
        }
    }
}

struct ActivityRow: View {
    let activity: ComposeApp.Activity

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: iconForType(activity.type))
                .font(.subheadline)
                .foregroundStyle(Color.nextcloudBlue)
                .frame(width: 24, height: 24)

            VStack(alignment: .leading, spacing: 4) {
                Text(activity.subject)
                    .font(.subheadline)

                Text(formatDate(activity.datetime))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }

    private func iconForType(_ type: String) -> String {
        switch type {
        case "card_created": return "plus.circle"
        case "card_updated": return "pencil.circle"
        case "card_deleted": return "trash.circle"
        case "comment_created": return "bubble.left"
        default: return "clock"
        }
    }

    private func formatDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }
}
