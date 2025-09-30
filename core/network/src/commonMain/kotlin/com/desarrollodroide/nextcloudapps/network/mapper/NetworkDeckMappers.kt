package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CloneBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.CloseSessionRequest
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.ConfigResponse
import com.desarrollodroide.nextcloudapps.model.deck.CreateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.CreateCommentRequest
import com.desarrollodroide.nextcloudapps.model.deck.CreateLabelRequest
import com.desarrollodroide.nextcloudapps.model.deck.CreateSessionRequest
import com.desarrollodroide.nextcloudapps.model.deck.CreateStackRequest
import com.desarrollodroide.nextcloudapps.model.deck.ExtendedData
import com.desarrollodroide.nextcloudapps.model.deck.FileInfo
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.GroupLimit
import com.desarrollodroide.nextcloudapps.model.deck.Mention
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.ReorderCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SessionResponse
import com.desarrollodroide.nextcloudapps.model.deck.SetConfigRequest
import com.desarrollodroide.nextcloudapps.model.deck.SyncSessionRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCommentRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateLabelRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentCreatorDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloneBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloseSessionRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ConfigDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateCommentRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateSessionRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateStackRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ExtendedDataDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.FileInfoDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.GroupLimitDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.MentionDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.PermissionsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ReorderCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.SessionDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.SetConfigRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.SyncSessionRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCommentRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateStackRequestDTO

fun BoardDTO.toDomain(): Board = Board(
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
    lastModified = lastModified.toLong(), // Convert Int to Long
    settings = settings.toDomain(),
    etag = etag
)

fun BoardSettingsDTO.toDomain(): BoardSettings = BoardSettings(
    notifyDue = notifyDue,
    calendar = calendar
)

fun OwnerDTO.toDomain(): Owner = Owner(
    primaryKey = primaryKey,
    uid = uid,
    displayname = displayname
)

fun PermissionsDTO.toDomain(): Permissions = Permissions(
    read = read,
    edit = edit,
    manage = manage,
    share = share
)

fun AclRuleDTO.toDomain(): AclRule = AclRule(
    id = id,
    participant = participant.toDomain(),
    type = type,
    boardId = boardId,
    permissionEdit = permissionEdit,
    permissionShare = permissionShare,
    permissionManage = permissionManage,
    owner = owner
)

fun StackDTO.toDomain(): Stack = Stack(
    id = id,
    title = title,
    boardId = boardId,
    deletedAt = deletedAt,
    lastModified = lastModified.toLong(), // Convert Int to Long
    cards = cards.map { it.toDomain() },
    order = order,
    etag = etag
)

fun CardDTO.toDomain(): Card = Card(
    id = id,
    title = title,
    description = description,
    stackId = stackId,
    type = type,
    lastModified = lastModified.toLong(), // Convert Int to Long
    createdAt = createdAt.toLong(), // Convert Int to Long
    labels = labels?.map { it.toDomain() },
    assignedUsers = assignedUsers?.map { it.toDomain() },
    attachments = attachments?.map { it.toDomain() },
    attachmentCount = attachmentCount,
    owner = owner.uid,
    order = order,
    archived = archived,
    done = done,
    duedate = duedate,
    deletedAt = deletedAt,
    commentsUnread = commentsUnread,
    overdue = overdue,
    etag = etag
)

fun AssignedUserDTO.toDomain(): AssignedUser = AssignedUser(
    id = id,
    participant = participant.toDomain(),
    cardId = cardId
)

fun LabelDTO.toDomain(): Label = Label(
    id = id,
    title = title,
    color = color,
    boardId = boardId,
    cardId = cardId
)

fun AttachmentDTO.toDomain(): Attachment = Attachment(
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

fun ExtendedDataDTO.toDomain(): ExtendedData = ExtendedData(
    path = path,
    fileid = fileid,
    data = data,
    filesize = filesize,
    mimetype = mimetype,
    info = info?.toDomain(),
    hasPreview = hasPreview,
    permissions = permissions,
    attachmentCreator = attachmentCreator?.toDomain()
)

fun AttachmentCreatorDTO.toDomain(): com.desarrollodroide.nextcloudapps.model.deck.AttachmentCreator =
    com.desarrollodroide.nextcloudapps.model.deck.AttachmentCreator(
        displayName = displayName,
        id = id,
        email = email
    )

fun FileInfoDTO.toDomain(): FileInfo = FileInfo(
    dirname = dirname,
    basename = basename,
    extension = extension,
    filename = filename
)

fun CommentDTO.toDomain(): Comment = Comment(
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

fun MentionDTO.toDomain(): Mention = Mention(
    mentionId = mentionId,
    mentionType = mentionType,
    mentionDisplayName = mentionDisplayName
)

// Config mappers
fun ConfigDTO.toDomain(): ConfigResponse = ConfigResponse(
    calendar = calendar,
    cardDetailsInModal = cardDetailsInModal,
    cardIdBadge = cardIdBadge,
    groupLimit = groupLimit?.map { it.toDomain() } ?: emptyList()
)

fun GroupLimitDTO.toDomain(): GroupLimit = GroupLimit(
    id = id,
    displayname = displayname
)

fun SessionDTO.toDomain(): SessionResponse = SessionResponse(
    token = token
)

// Request DTOs mappers
fun CreateBoardRequest.toDTO(): CreateBoardRequestDTO = CreateBoardRequestDTO(
    title = title,
    color = color
)

fun UpdateBoardRequest.toDTO(): UpdateBoardRequestDTO = UpdateBoardRequestDTO(
    title = title,
    color = color,
    archived = archived
)

fun CloneBoardRequest.toDTO(): CloneBoardRequestDTO = CloneBoardRequestDTO(
    withCards = withCards,
    withAssignments = withAssignments,
    withLabels = withLabels,
    withDueDate = withDueDate,
    moveCardsToLeftStack = moveCardsToLeftStack,
    restoreArchivedCards = restoreArchivedCards
)

fun CreateStackRequest.toDTO(): CreateStackRequestDTO = CreateStackRequestDTO(
    title = title,
    order = order
)

fun UpdateStackRequest.toDTO(): UpdateStackRequestDTO = UpdateStackRequestDTO(
    title = title,
    order = order
)

fun CreateCardRequest.toDTO(): CreateCardRequestDTO = CreateCardRequestDTO(
    title = title,
    type = type,
    order = order,
    description = description,
    duedate = duedate
)

fun UpdateCardRequest.toDTO(): UpdateCardRequestDTO = UpdateCardRequestDTO(
    title = title,
    description = description,
    type = type,
    owner = owner,
    order = order,
    duedate = duedate,
    archived = archived,
    done = done
)

fun ReorderCardRequest.toDTO(): ReorderCardRequestDTO = ReorderCardRequestDTO(
    order = order,
    stackId = stackId
)

fun CreateCommentRequest.toDTO(): CreateCommentRequestDTO = CreateCommentRequestDTO(
    message = message,
    parentId = parentId
)

fun UpdateCommentRequest.toDTO(): UpdateCommentRequestDTO = UpdateCommentRequestDTO(
    message = message
)

fun CreateLabelRequest.toDTO(): CreateLabelRequestDTO = CreateLabelRequestDTO(
    title = title,
    color = color
)

fun UpdateLabelRequest.toDTO(): UpdateLabelRequestDTO = UpdateLabelRequestDTO(
    title = title,
    color = color
)

// Session and Config request mappers
fun SetConfigRequest.toDTO(): SetConfigRequestDTO = SetConfigRequestDTO(
    value = value
)

fun CreateSessionRequest.toDTO(): CreateSessionRequestDTO = CreateSessionRequestDTO(
    boardId = boardId
)

fun SyncSessionRequest.toDTO(): SyncSessionRequestDTO = SyncSessionRequestDTO(
    boardId = boardId,
    token = token
)

fun CloseSessionRequest.toDTO(): CloseSessionRequestDTO = CloseSessionRequestDTO(
    boardId = boardId,
    token = token
)
