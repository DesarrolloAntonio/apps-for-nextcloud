import SwiftUI
import ComposeApp

struct CommentsTab: View {
    let comments: [Comment]
    let isLoading: Bool
    /// Empty because loading failed, not because there are none.
    var loadFailed: Bool = false
    @Binding var newCommentText: String
    let onAddComment: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            if isLoading {
                ProgressView("Loading comments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if comments.isEmpty && loadFailed {
                ContentUnavailableView(
                    "Couldn't load comments",
                    systemImage: "wifi.slash",
                    description: Text("Check your connection and open this tab again")
                )
            } else if comments.isEmpty {
                Spacer()
                ContentUnavailableView(
                    "No Comments",
                    systemImage: "bubble.left",
                    description: Text("Be the first to comment")
                )
                Spacer()
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(comments, id: \.id) { comment in
                            CommentRow(comment: comment)
                            Divider()
                        }
                    }
                    .padding(.horizontal)
                }
            }

            commentInput
        }
    }

    private var commentInput: some View {
        HStack(spacing: 12) {
            TextField("Add a comment...", text: $newCommentText)
                .textFieldStyle(.roundedBorder)

            Button {
                onAddComment()
            } label: {
                Image(systemName: "paperplane.fill")
                    .foregroundStyle(.tint)
            }
            .disabled(newCommentText.trimmingCharacters(in: .whitespaces).isEmpty)
        }
        .padding()
        .background(Color(.systemBackground))
    }
}

struct CommentRow: View {
    let comment: Comment

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(comment.actorDisplayName)
                    .font(.subheadline.bold())

                Spacer()

                Text(formatDate(comment.creationDateTime))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Text(comment.message)
                .font(.body)
        }
        .padding(.vertical, 4)
    }

    /// The comment timestamp, in the device's time zone.
    ///
    /// Taking the first 10 characters of the string would lose the time and also **get the day wrong**
    /// for early-morning comments: the server sends UTC, and one written at 00:30 in Madrid arrives as
    /// 22:30 of the previous day.
    private func formatDate(_ dateString: String) -> String {
        ServerDates.formatDateTime(dateString)
    }
}
