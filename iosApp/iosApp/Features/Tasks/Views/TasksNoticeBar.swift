import SwiftUI
import ComposeApp

/// What there is to tell, at the bottom of the screen. What was done to a task can be taken back from here.
///
/// The model counts its time: the same notice may be on two screens, one on top of the other.
private struct TasksNoticeBar: ViewModifier {
    @ObservedObject var model: TasksModel

    func body(content: Content) -> some View {
        content
            .overlay(alignment: .bottom) {
                if let notice = model.notice {
                    HStack(spacing: 12) {
                        Text(text(of: notice))
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .onTapGesture { model.noticeOver() }
                        if case .undo = notice {
                            Button { withAnimation(.snappy) { model.undo() } } label: { Text("Undo").fingerSized() }
                                .fontWeight(.semibold)
                                .accessibilityIdentifier("tasks_undo")
                        }
                    }
                    .font(.subheadline)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 13)
                    .background {
                        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
                        // In dark, without the edge it would not be told from the screen.
                        shape.fill(.black.opacity(0.85)).overlay { shape.strokeBorder(.white.opacity(0.16)) }
                    }
                    .frame(maxWidth: 480)
                    .padding(.horizontal, MistScheme.pad)
                    .padding(.bottom, 12)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .accessibilityElement(children: .contain)
                }
            }
            .animation(.easeInOut(duration: 0.2), value: model.notice)
            .onChange(of: model.notice) { _, notice in
                if let notice { AccessibilityNotification.Announcement(text(of: notice)).post() }
            }
    }

    private func text(of notice: TasksModel.Notice) -> String {
        switch notice {
        case .message(let text): return text
        case .undo(let offer):
            // If it repeats it is not over, and that is the news.
            return offer.next.map { String(localized: "Done. Next one: \($0.fullText(now: model.state.now))") }
                ?? offer.message.localized
        }
    }
}

extension View {
    func tasksNotices(_ model: TasksModel) -> some View { modifier(TasksNoticeBar(model: model)) }
}
