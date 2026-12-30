import SwiftUI
import ComposeApp

struct ActivityTab: View {
    let activities: [ComposeApp.Activity]
    let isLoading: Bool
    /// Empty because it could not be loaded, not because there is nothing.
    var loadFailed: Bool = false

    var body: some View {
        Group {
            if isLoading {
                SwiftUI.ProgressView("Loading activity...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if activities.isEmpty && loadFailed {
                ContentUnavailableView(
                    "Couldn't load the activity",
                    systemImage: "wifi.slash",
                    description: Text("Check your connection and open this tab again")
                )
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
            Image(systemName: icon)
                .font(.subheadline)
                .foregroundStyle(.tint)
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

    private var icon: String {
        switch ActivityKindKt.activityKindOf(iconUrl: activity.icon, sentence: activity.subject) {
        case .comment: return "bubble.left"
        case .attachment: return "paperclip"
        case .label: return "tag"
        case .created: return "plus.circle"
        case .deleted: return "trash.circle"
        case .archived: return "archivebox"
        case .restored: return "arrow.uturn.backward.circle"
        case .moved: return "arrow.right.circle"
        case .description_: return "text.alignleft"
        case .dueDate: return "calendar"
        case .done: return "checkmark.circle"
        case .assigned: return "person"
        case .renamed, .changed: return "pencil.circle"
        default: return "clock"
        }
    }

    /// Same case as in the comments: the server sends UTC and cutting the string loses the time
    /// and gets the day wrong in the early hours.
    private func formatDate(_ dateString: String) -> String {
        ServerDates.formatDateTime(dateString)
    }
}
