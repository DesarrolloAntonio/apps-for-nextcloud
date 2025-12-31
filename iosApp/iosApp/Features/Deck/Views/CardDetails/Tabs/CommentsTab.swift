import SwiftUI
import ComposeApp

struct CommentsTab: View {
    let comments: [Comment]
    let isLoading: Bool
    @Binding var newCommentText: String
    let onAddComment: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            if isLoading {
                ProgressView("Loading comments...")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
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
                    .foregroundStyle(Color.nextcloudBlue)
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

    private func formatDate(_ dateString: String) -> String {
        if dateString.count >= 10 {
            return String(dateString.prefix(10))
        }
        return dateString
    }
}
