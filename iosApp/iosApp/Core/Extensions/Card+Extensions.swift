import ComposeApp

extension Card {
    /// Creates a copy of the Card with only the specified properties changed.
    /// All other properties retain their current values.
    func copyWith(
        title: String? = nil,
        description: String?? = .none,
        labels: [ComposeApp.Label]?? = .none,
        assignedUsers: [AssignedUser]?? = .none,
        archived: Bool? = nil,
        done: String?? = .none,
        duedate: String?? = .none,
        color: String?? = .none,
        startdate: String?? = .none
    ) -> Card {
        return doCopy(
            id: id,
            title: title ?? self.title,
            description: description == .none ? description_ : description!,
            stackId: stackId,
            type: type,
            lastModified: lastModified,
            createdAt: createdAt,
            labels: labels == .none ? self.labels : labels!,
            assignedUsers: assignedUsers == .none ? self.assignedUsers : assignedUsers!,
            attachments: attachments,
            attachmentCount: attachmentCount,
            owner: owner,
            order: order,
            archived: archived ?? self.archived,
            done: done == .none ? self.done : done!,
            duedate: duedate == .none ? self.duedate : duedate!,
            color: color == .none ? self.color : color!,
            startdate: startdate == .none ? self.startdate : startdate!,
            deletedAt: deletedAt,
            commentsUnread: commentsUnread,
            commentsCount: commentsCount,
            overdue: overdue,
            etag: etag,
            // Ojo: `doCopy` lleva TODOS los parámetros a mano, así que cada campo nuevo del `Card`
            // de Kotlin hay que añadirlo aquí o Xcode deja de compilar.
            referenceData: referenceData
        )
    }
}
