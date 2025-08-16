package com.nextcloud.apps.network.model

// Estos son los modelos que retornan las APIs después del mapeo
// Son independientes de los DTOs y de los modelos de dominio

data class Board(
    val id: Long,
    val title: String,
    val owner: Owner,
    val color: String,
    val archived: Boolean = false,
    val labels: List<Label> = emptyList(),
    val acl: List<AclRule> = emptyList(),
    val permissions: Permissions,
    val users: List<Owner> = emptyList(),
    val shared: Int = 0,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val settings: BoardSettings? = null,
    val etag: String? = null
)

data class Owner(
    val primaryKey: String,
    val uid: String,
    val displayname: String? = null
)

data class Permissions(
    val read: Boolean = false,
    val edit: Boolean = false,
    val manage: Boolean = false,
    val share: Boolean = false
)

data class BoardSettings(
    val notifyDue: String = "off",
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false
)

data class AclRule(
    val id: Long,
    val participant: Owner,
    val type: Int,
    val boardId: Long,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false,
    val owner: Boolean = false
)

data class Stack(
    val id: Long,
    val title: String,
    val boardId: Long,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val cards: List<Card> = emptyList(),
    val order: Int,
    val etag: String? = null
)

data class Card(
    val id: Long,
    val title: String,
    val description: String? = null,
    val stackId: Long,
    val type: String = "plain",
    val lastModified: Long,
    val createdAt: Long,
    val labels: List<Label>? = null,
    val assignedUsers: List<AssignedUser>? = null,
    val attachments: List<Attachment>? = null,
    val attachmentCount: Int? = null,
    val owner: String,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null,
    val deletedAt: Long = 0,
    val commentsUnread: Int = 0,
    val overdue: Int = 0,
    val etag: String? = null
)

data class AssignedUser(
    val id: Long,
    val participant: Owner,
    val cardId: Long
)

data class Label(
    val id: Long,
    val title: String,
    val color: String,
    val boardId: Long,
    val cardId: Long? = null
)

data class Attachment(
    val id: Long,
    val cardId: Long,
    val type: String,
    val data: String,
    val lastModified: Long,
    val createdAt: Long,
    val createdBy: String,
    val deletedAt: Long = 0,
    val extendedData: ExtendedData? = null
)

data class ExtendedData(
    val filesize: Long,
    val mimetype: String,
    val info: FileInfo? = null
)

data class FileInfo(
    val dirname: String,
    val basename: String,
    val extension: String,
    val filename: String
)

data class Comment(
    val id: Long,
    val objectId: Long,
    val message: String,
    val actorId: String,
    val actorType: String,
    val actorDisplayName: String,
    val creationDateTime: String,
    val mentions: List<Mention> = emptyList(),
    val replyTo: Comment? = null
)

data class Mention(
    val mentionId: String,
    val mentionType: String,
    val mentionDisplayName: String
)

// Request models
data class CreateBoardRequest(
    val title: String,
    val color: String
)

data class UpdateBoardRequest(
    val title: String? = null,
    val color: String? = null,
    val archived: Boolean? = null
)

data class CloneBoardRequest(
    val withCards: Boolean = false,
    val withAssignments: Boolean = false,
    val withLabels: Boolean = false,
    val withDueDate: Boolean = false,
    val moveCardsToLeftStack: Boolean = false,
    val restoreArchivedCards: Boolean = false
)

data class CreateStackRequest(
    val title: String,
    val order: Int = 999
)

data class UpdateStackRequest(
    val title: String? = null,
    val order: Int? = null
)

data class CreateCardRequest(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null
)

data class UpdateCardRequest(
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val owner: String? = null,
    val order: Int? = null,
    val duedate: String? = null,
    val archived: Boolean? = null,
    val done: String? = null
)

data class ReorderCardRequest(
    val order: Int,
    val stackId: Long
)

data class CreateLabelRequest(
    val title: String,
    val color: String
)

data class UpdateLabelRequest(
    val title: String? = null,
    val color: String? = null
)

data class CreateCommentRequest(
    val message: String,
    val parentId: Long? = null
)

data class UpdateCommentRequest(
    val message: String
)

data class SetConfigRequest(
    val value: String
)

data class CreateSessionRequest(
    val boardId: Long
)

data class SyncSessionRequest(
    val boardId: Long,
    val token: String
)

data class CloseSessionRequest(
    val boardId: Long,
    val token: String
)

data class SessionResponse(
    val token: String
)

data class ConfigResponse(
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false,
    val groupLimit: List<GroupLimit> = emptyList()
)

data class GroupLimit(
    val id: String,
    val displayname: String
)

data class OcsResponse<T>(
    val ocs: OcsWrapper<T>
)

data class OcsWrapper<T>(
    val meta: OcsMeta,
    val data: T
)

data class OcsMeta(
    val status: String,
    val statuscode: Int,
    val message: String
)
