package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.model.deck.cardBoardOrder
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithStacks
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.CardWithDetails
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.StackWithCards
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.ExtendedData
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.PendingCloneOp
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

fun BoardEntity.toDomain(): Board = Board(
    id = id,
    title = title,
    color = color,
    archived = archived,
    owner = Owner(
        primaryKey = ownerUid,
        uid = ownerUid,
        displayname = ownerDisplayName
    ),
    permissions = Permissions(
        read = permissionRead,
        edit = permissionEdit,
        manage = permissionManage,
        share = permissionShare
    ),
    lastModified = lastModified,
    etag = etag,
    shared = shared,
    deletedAt = deletedAt,
    labels = emptyList(),
    acl = emptyList(),
    users = emptyList(),
    settings = BoardSettings(
        notifyDue = settingsNotifyDue,
        calendar = settingsCalendar
    ),
    syncStatus = syncStatus
)

@OptIn(ExperimentalTime::class)
fun Board.toEntity(): BoardEntity = BoardEntity(
    id = id,
    title = title,
    color = color,
    archived = archived,
    ownerUid = owner.uid,
    ownerDisplayName = owner.displayname,
    lastModified = lastModified,
    etag = etag,
    shared = shared,
    deletedAt = deletedAt,
    permissionRead = permissions.read,
    permissionEdit = permissions.edit,
    permissionManage = permissions.manage,
    permissionShare = permissions.share,
    settingsNotifyDue = settings.notifyDue,
    settingsCalendar = settings.calendar,
    syncStatus = syncStatus ?: SyncStatus.SYNCED,
    cachedAt = kotlin.time.Clock.System.now().toEpochMilliseconds()
)

fun BoardWithStacks.toDomain(): Board = board.toDomain().copy(
    labels = labels.filter { it.syncStatus != SyncStatus.PENDING_DELETE }.map { it.toDomain() }
)

// Stack Mappers
fun StackEntity.toDomain(): Stack = Stack(
    id = id,
    boardId = boardId,
    title = title,
    order = order,
    etag = etag,
    lastModified = lastModified, // Already Long
    deletedAt = deletedAt,
    cards = emptyList()
)

@OptIn(ExperimentalTime::class)
fun Stack.toEntity(boardId: Int): StackEntity = StackEntity(
    id = id,
    boardId = boardId,
    title = title,
    order = order,
    etag = etag,
    lastModified = lastModified, // Already Long
    deletedAt = deletedAt,
    syncStatus = SyncStatus.SYNCED,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

fun StackWithCards.toDomain(): Stack = stack.toDomain().copy(
    cards = cards.map { it.toDomain() }.sortedWith(cardBoardOrder) // temporary cards last
)

// Card Mappers
fun CardEntity.toDomain(): Card = Card(
    id = id,
    stackId = stackId,
    title = title,
    description = description,
    type = type,
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    owner = owner,
    lastModified = lastModified, // Already Long
    createdAt = createdAt, // Already Long
    deletedAt = deletedAt,
    commentsUnread = commentsUnread,
    commentsCount = commentsCount,
    attachmentCount = attachmentCount,
    overdue = overdue,
    etag = etag,
    referenceData = referenceData,
    color = color,
    startdate = startdate,
    labels = null,
    assignedUsers = null,
    attachments = null
)

@OptIn(ExperimentalTime::class)
fun Card.toEntity(): CardEntity = CardEntity(
    id = id,
    stackId = stackId,
    title = title,
    description = description,
    type = type,
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    owner = owner,
    lastModified = lastModified, // Already Long
    createdAt = createdAt, // Already Long
    deletedAt = deletedAt,
    commentsUnread = commentsUnread,
    commentsCount = commentsCount,
    attachmentCount = attachmentCount ?: 0,
    overdue = overdue,
    etag = etag,
    referenceData = referenceData,
    color = color,
    startdate = startdate,
    syncStatus = SyncStatus.SYNCED,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

fun PendingCloneOpEntity.toDomain(): PendingCloneOp = PendingCloneOp(
    tempCardId = tempCardId,
    sourceCardId = sourceCardId,
    targetBoardId = targetBoardId,
    targetStackId = targetStackId,
    restoreDuedate = restoreDuedate
)

fun PendingCloneOp.toEntity(): PendingCloneOpEntity = PendingCloneOpEntity(
    tempCardId = tempCardId,
    sourceCardId = sourceCardId,
    targetBoardId = targetBoardId,
    targetStackId = targetStackId,
    restoreDuedate = restoreDuedate
)

fun CardWithDetails.toDomain(): Card = card.toDomain().copy(
    labels = labels.filter { it.syncStatus != SyncStatus.PENDING_DELETE }.map { it.toDomain() },
    assignedUsers = assignedUsers.map { it.toDomain() }
)

// Label Mappers
fun LabelEntity.toDomain(): Label = Label(
    id = id,
    title = title,
    color = color,
    boardId = boardId,
    cardId = null,
    lastModified = lastModified,
    etag = etag
)

@OptIn(ExperimentalTime::class)
fun Label.toEntity(boardId: Int): LabelEntity = LabelEntity(
    id = id,
    boardId = boardId,
    title = title,
    color = color,
    etag = etag,
    lastModified = if (lastModified > 0) lastModified else Clock.System.now().toEpochMilliseconds()
)

// AssignedUser Mappers
fun AssignedUserEntity.toDomain(): AssignedUser = AssignedUser(
    id = id,
    participant = Owner(
        primaryKey = participantPrimaryKey,
        uid = participantUid,
        displayname = participantDisplayName
    ),
    cardId = cardId
)

fun AssignedUser.toEntity(syncStatus: SyncStatus = SyncStatus.SYNCED): AssignedUserEntity = AssignedUserEntity(
    id = id,
    cardId = cardId,
    participantUid = participant.uid,
    participantDisplayName = participant.displayname,
    participantPrimaryKey = participant.primaryKey,
    syncStatus = syncStatus
)

fun AclRuleEntity.toDomain(): AclRule =
    AclRule(
        id = id,
        participant = Owner(
            primaryKey = participantPrimaryKey,
            uid = participantUid,
            displayname = participantDisplayname
        ),
        type = type,
        boardId = boardId,
        permissionEdit = permissionEdit,
        permissionShare = permissionShare,
        permissionManage = permissionManage,
        owner = owner
    )

fun AclRule.toEntity(): AclRuleEntity =
    AclRuleEntity(
        id = id,
        boardId = boardId,
        participantPrimaryKey = participant.primaryKey,
        participantUid = participant.uid,
        participantDisplayname = participant.displayname,
        participantType = null,
        type = type,
        permissionEdit = permissionEdit,
        permissionShare = permissionShare,
        permissionManage = permissionManage,
        owner = owner
    )

fun BoardWithAcl.toDomain(): Board = board.toDomain().copy(
    acl = acl.map { it.toDomain() },
    // The people. A group or a team has access too, but a card cannot be assigned to it as if it were somebody.
    users = buildList {
        add(board.toDomain().owner)
        addAll(acl.filter { it.type == AclRule.TYPE_USER }.map { it.toDomain().participant })
    }.distinctBy { it.uid }
)

// Comment Mappers
fun CommentEntity.toDomain(): Comment = Comment(
    id = id,
    objectId = cardId,
    message = message,
    actorId = actorId,
    actorType = actorType,
    actorDisplayName = actorDisplayName,
    creationDateTime = creationDateTime,
    replyTo = null
)

/**
 * Maps a list of CommentEntity to Comment domain objects, resolving replyTo references.
 * This is needed because CommentEntity only stores the parent comment ID,
 * but the Comment domain model expects the full Comment object for replyTo.
 */
fun List<CommentEntity>.toDomainWithReplyTo(): List<Comment> {
    // First pass: create a map of id -> basic Comment (without replyTo)
    val commentMap = this.associate { entity ->
        entity.id to entity.toDomain()
    }

    // Second pass: resolve replyTo references
    return this.map { entity ->
        val parentComment = entity.replyTo?.let { parentId ->
            commentMap[parentId]
        }
        entity.toDomain().copy(replyTo = parentComment)
    }
}

@OptIn(ExperimentalTime::class)
fun Comment.toEntity(): CommentEntity = CommentEntity(
    id = id,
    cardId = objectId,
    message = message,
    actorId = actorId,
    actorType = actorType,
    actorDisplayName = actorDisplayName,
    creationDateTime = creationDateTime,
    replyTo = replyTo?.id,
    cachedAt = Clock.System.now().toEpochMilliseconds(),
    syncStatus = SyncStatus.SYNCED
)

fun AttachmentEntity.toDomain(): Attachment = Attachment(
    id = id,
    cardId = cardId,
    type = type,
    data = data,
    lastModified = lastModified,
    createdAt = createdAt,
    createdBy = createdBy,
    deletedAt = deletedAt,
    extendedData = if (extendedDataFilesize != null) {
        ExtendedData(
            path = extendedDataPath,
            fileid = extendedDataFileid,
            data = extendedDataData,
            filesize = extendedDataFilesize,
            mimetype = extendedDataMimetype ?: "",
            info = null,
            hasPreview = extendedDataHasPreview,
            permissions = extendedDataPermissions,
            attachmentCreator = null
        )
    } else null
)

fun Attachment.toEntity(): AttachmentEntity = AttachmentEntity(
    id = id,
    cardId = cardId,
    type = type,
    data = data,
    lastModified = lastModified,
    createdAt = createdAt,
    createdBy = createdBy,
    deletedAt = deletedAt,
    extendedDataPath = extendedData?.path,
    extendedDataFileid = extendedData?.fileid,
    extendedDataData = extendedData?.data,
    extendedDataFilesize = extendedData?.filesize,
    extendedDataMimetype = extendedData?.mimetype,
    extendedDataHasPreview = extendedData?.hasPreview,
    extendedDataPermissions = extendedData?.permissions
)
