package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.deck.AttachmentCreator
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.ExtendedData
import com.desarrollodroide.nextcloudapps.model.deck.FileInfo
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Mention
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentCreatorDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ExtendedDataDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.FileInfoDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.MentionDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.PermissionsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO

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
    stacks = stacks.map { it.toDomain() },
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
    color = color,
    startdate = startdate,
    deletedAt = deletedAt,
    commentsUnread = commentsUnread,
    commentsCount = commentsCount,
    overdue = overdue,
    etag = etag,
    referenceData = referenceData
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
    boardId = boardId ?: 0, // null in /stacks/archived endpoint
    cardId = cardId,
    lastModified = 0, // DTO doesn't provide this
    etag = null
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

fun AttachmentCreatorDTO.toDomain(): AttachmentCreator =
    AttachmentCreator(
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

// Request DTOs mappers

// NOTE: there is deliberately no `UpdateCardRequest.toDTO()`. `UpdateCardRequest` is a *patch*
// (see model/deck/Patch.kt); it cannot be mapped field-for-field without the cached card, so the
// merge lives in `CardRepositoryImpl.updateCard`, the single place that has it.

// Session request mappers

// Activity mapper
fun ActivityDTO.toDomain(): Activity = Activity(
    activityId = activityId,
    app = app,
    type = type,
    user = user,
    subject = subject,
    objectType = objectType,
    objectId = objectId,
    objectName = objectName,
    datetime = datetime,
    icon = icon,
    link = link
)
