package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BoardDto(
    val id: Long,
    val title: String,
    val owner: OwnerDto,
    val color: String,
    val archived: Boolean = false,
    val labels: List<LabelDto> = emptyList(),
    val acl: List<AclRuleDto> = emptyList(),
    val permissions: PermissionsDto,
    val users: List<OwnerDto> = emptyList(),
    val shared: Int = 0,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val settings: BoardSettingsDto? = null,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class OwnerDto(
    val primaryKey: String,
    val uid: String,
    val displayname: String? = null
)

@Serializable
data class PermissionsDto(
    @SerialName("PERMISSION_READ")
    val read: Boolean = false,
    @SerialName("PERMISSION_EDIT")
    val edit: Boolean = false,
    @SerialName("PERMISSION_MANAGE")
    val manage: Boolean = false,
    @SerialName("PERMISSION_SHARE")
    val share: Boolean = false
)

@Serializable
data class BoardSettingsDto(
    @SerialName("notify-due")
    val notifyDue: String = "off",
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false
)

@Serializable
data class AclRuleDto(
    val id: Long,
    val participant: OwnerDto,
    val type: Int,
    val boardId: Long,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false,
    val owner: Boolean = false
)

@Serializable
data class CreateBoardRequestDto(
    val title: String,
    val color: String
)

@Serializable
data class UpdateBoardRequestDto(
    val title: String? = null,
    val color: String? = null,
    val archived: Boolean? = null
)

@Serializable
data class CloneBoardRequestDto(
    val withCards: Boolean = false,
    val withAssignments: Boolean = false,
    val withLabels: Boolean = false,
    val withDueDate: Boolean = false,
    val moveCardsToLeftStack: Boolean = false,
    val restoreArchivedCards: Boolean = false
)

@Serializable
data class AddAclRequestDto(
    val type: Int,
    val participant: String,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false
)
