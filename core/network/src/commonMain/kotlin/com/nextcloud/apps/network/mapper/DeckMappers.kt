package com.nextcloud.apps.network.mapper

import com.nextcloud.apps.network.dto.deck.*
import com.nextcloud.apps.network.model.*

// Board Mappers
fun BoardDto.toDomain(): Board = Board(
    id = id,
    title = title,
    owner = owner.toDomain(),
    color = color,
    archived = archived,
    labels = labels.map { it.toDomain() },
    acl = acl.map { it.toDomain() },
    permissions = permissions.toDomain(),
    users = users.map { it.toDomain() },
    shared = shared,
    deletedAt = deletedAt,
    lastModified = lastModified,
    settings = settings?.toDomain(),
    etag = etag
)

fun OwnerDto.toDomain(): Owner = Owner(
    primaryKey = primaryKey,
    uid = uid,
    displayname = displayname
)

fun PermissionsDto.toDomain(): Permissions = Permissions(
    read = read,
    edit = edit,
    manage = manage,
    share = share
)

fun BoardSettingsDto.toDomain(): BoardSettings = BoardSettings(
    notifyDue = notifyDue,
    calendar = calendar,
    cardDetailsInModal = cardDetailsInModal,
    cardIdBadge = cardIdBadge
)

fun AclRuleDto.toDomain(): AclRule = AclRule(
    id = id,
    participant = participant.toDomain(),
    type = type,
    boardId = boardId,
    permissionEdit = permissionEdit,
    permissionShare = permissionShare,
    permissionManage = permissionManage,
    owner = owner
)

// Stack Mappers
fun StackDto.toDomain(): Stack = Stack(
    id = id,
    title = title,
    boardId = boardId,
    deletedAt = deletedAt,
    lastModified = lastModified,
    cards = cards.map { it.toDomain() },
    order = order,
    etag = etag
)

// Card Mappers
fun CardDto.toDomain(): Card = Card(
    id = id,
    title = title,
    description = description,
    stackId = stackId,
    type = type,
    lastModified = lastModified,
    createdAt = createdAt,
    labels = labels?.map { it.toDomain() },
    assignedUsers = assignedUsers?.map { it.toDomain() },
    attachments = attachments?.map { it.toDomain() },
    attachmentCount = attachmentCount,
    owner = owner,
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    deletedAt = deletedAt,
    commentsUnread = commentsUnread,
    overdue = overdue,
    etag = etag
)

fun AssignedUserDto.toDomain(): AssignedUser = AssignedUser(
    id = id,
    participant = participant.toDomain(),
    cardId = cardId
)

// Label Mappers
fun LabelDto.toDomain(): Label = Label(
    id = id,
    title = title,
    color = color,
    boardId = boardId,
    cardId = cardId
)

// Attachment Mappers
fun AttachmentDto.toDomain(): Attachment = Attachment(
    id = id,
    cardId = cardId,
    type = type,
    data = data,
    lastModified = lastModified,
    createdAt = createdAt,
    createdBy = createdBy,
    deletedAt = deletedAt,
    extendedData = extendedData?.toDomain()
)

fun ExtendedDataDto.toDomain(): ExtendedData = ExtendedData(
    filesize = filesize,
    mimetype = mimetype,
    info = info?.toDomain()
)

fun FileInfoDto.toDomain(): FileInfo = FileInfo(
    dirname = dirname,
    basename = basename,
    extension = extension,
    filename = filename
)

// Comment Mappers
fun CommentDto.toDomain(): Comment = Comment(
    id = id,
    objectId = objectId,
    message = message,
    actorId = actorId,
    actorType = actorType,
    actorDisplayName = actorDisplayName,
    creationDateTime = creationDateTime,
    mentions = mentions.map { it.toDomain() },
    replyTo = replyTo?.toDomain()
)

fun MentionDto.toDomain(): Mention = Mention(
    mentionId = mentionId,
    mentionType = mentionType,
    mentionDisplayName = mentionDisplayName
)

// Config Mappers
fun ConfigResponseDto.toDomain(): ConfigResponse = ConfigResponse(
    calendar = calendar,
    cardDetailsInModal = cardDetailsInModal,
    cardIdBadge = cardIdBadge,
    groupLimit = groupLimit.map { it.toDomain() }
)

fun GroupLimitDto.toDomain(): GroupLimit = GroupLimit(
    id = id,
    displayname = displayname
)

// Session Mappers
fun SessionResponseDto.toDomain(): SessionResponse = SessionResponse(
    token = token
)

// Request Mappers (Domain to DTO)
fun CreateBoardRequest.toDto(): CreateBoardRequestDto = CreateBoardRequestDto(
    title = title,
    color = color
)

fun UpdateBoardRequest.toDto(): UpdateBoardRequestDto = UpdateBoardRequestDto(
    title = title,
    color = color,
    archived = archived
)

fun CloneBoardRequest.toDto(): CloneBoardRequestDto = CloneBoardRequestDto(
    withCards = withCards,
    withAssignments = withAssignments,
    withLabels = withLabels,
    withDueDate = withDueDate,
    moveCardsToLeftStack = moveCardsToLeftStack,
    restoreArchivedCards = restoreArchivedCards
)

fun CreateStackRequest.toDto(): CreateStackRequestDto = CreateStackRequestDto(
    title = title,
    order = order
)

fun UpdateStackRequest.toDto(): UpdateStackRequestDto = UpdateStackRequestDto(
    title = title,
    order = order
)

fun CreateCardRequest.toDto(): CreateCardRequestDto = CreateCardRequestDto(
    title = title,
    type = type,
    order = order,
    description = description,
    duedate = duedate
)

fun UpdateCardRequest.toDto(): UpdateCardRequestDto = UpdateCardRequestDto(
    title = title,
    description = description,
    type = type,
    owner = owner,
    order = order,
    duedate = duedate,
    archived = archived,
    done = done
)

fun ReorderCardRequest.toDto(): ReorderCardRequestDto = ReorderCardRequestDto(
    order = order,
    stackId = stackId
)

fun CreateLabelRequest.toDto(): CreateLabelRequestDto = CreateLabelRequestDto(
    title = title,
    color = color
)

fun UpdateLabelRequest.toDto(): UpdateLabelRequestDto = UpdateLabelRequestDto(
    title = title,
    color = color
)

fun CreateCommentRequest.toDto(): CreateCommentRequestDto = CreateCommentRequestDto(
    message = message,
    parentId = parentId
)

fun UpdateCommentRequest.toDto(): UpdateCommentRequestDto = UpdateCommentRequestDto(
    message = message
)

fun SetConfigRequest.toDto(): SetConfigRequestDto = SetConfigRequestDto(
    value = value
)

fun CreateSessionRequest.toDto(): CreateSessionRequestDto = CreateSessionRequestDto(
    boardId = boardId
)

fun SyncSessionRequest.toDto(): SyncSessionRequestDto = SyncSessionRequestDto(
    boardId = boardId,
    token = token
)

fun CloseSessionRequest.toDto(): CloseSessionRequestDto = CloseSessionRequestDto(
    boardId = boardId,
    token = token
)
