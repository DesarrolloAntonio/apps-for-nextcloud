package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BoardDTO(
    val id: Long,
    val title: String,
    val owner: OwnerDTO,
    val color: String,
    val archived: Boolean = false,
    val labels: List<LabelDTO> = emptyList(),
    val acl: List<AclRuleDTO> = emptyList(),
    val permissions: PermissionsDTO,
    val users: List<OwnerDTO> = emptyList(),
    val shared: Int = 0,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val settings: BoardSettingsDTO? = null,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class OwnerDTO(
    val primaryKey: String,
    val uid: String,
    val displayname: String? = null
)

@Serializable
data class PermissionsDTO(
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
data class BoardSettingsDTO(
    @SerialName("notify-due")
    val notifyDue: String = "off",
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false
)

@Serializable
data class AclRuleDTO(
    val id: Long,
    val participant: OwnerDTO,
    val type: Int,
    val boardId: Long,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false,
    val owner: Boolean = false
)

@Serializable
data class CreateBoardRequestDTO(
    val title: String,
    val color: String
)

@Serializable
data class UpdateBoardRequestDTO(
    val title: String? = null,
    val color: String? = null,
    val archived: Boolean? = null
)

@Serializable
data class CloneBoardRequestDTO(
    val withCards: Boolean = false,
    val withAssignments: Boolean = false,
    val withLabels: Boolean = false,
    val withDueDate: Boolean = false,
    val moveCardsToLeftStack: Boolean = false,
    val restoreArchivedCards: Boolean = false
)

@Serializable
data class AddAclRequestDTO(
    val type: Int,
    val participant: String,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false
)

@Serializable
data class UpdateAclRequestDTO(
    val permissionEdit: Boolean? = null,
    val permissionShare: Boolean? = null,
    val permissionManage: Boolean? = null
)
