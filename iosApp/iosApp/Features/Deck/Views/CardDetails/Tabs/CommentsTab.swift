import SwiftUI
import ComposeApp

struct CommentsTab: View {
    let comments: [Comment]
    let isLoading: Bool
    /// F31: vacía porque no se pudo cargar, no porque no haya.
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

    /// La marca del comentario, en la zona del dispositivo.
    ///
    /// Antes se quedaba con los 10 primeros caracteres de la cadena, así que además de perder la
    /// hora **erraba el día** en los comentarios de madrugada: el servidor manda UTC, y uno escrito
    /// a las 00:30 en Madrid llega como las 22:30 del día anterior. Android tenía el mismo fallo con
    /// la hora (2026-09-03).
    private func formatDate(_ dateString: String) -> String {
        DateUtils.formatDateTime(dateString)
    }
}
