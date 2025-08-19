package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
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
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class Owner(
    val primaryKey: String,
    val uid: String,
    val displayname: String? = null
)

@Serializable
data class Permissions(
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
data class BoardSettings(
    @SerialName("notify-due")
    val notifyDue: String = "off",
    val calendar: Boolean = false,
    val cardDetailsInModal: Boolean = false,
    val cardIdBadge: Boolean = false
)

@Serializable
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

@Serializable
data class CreateBoardRequest(
    val title: String,
    val color: String
)

@Serializable
data class UpdateBoardRequest(
    val title: String? = null,
    val color: String? = null,
    val archived: Boolean? = null
)

@Serializable
data class CloneBoardRequest(
    val withCards: Boolean = false,
    val withAssignments: Boolean = false,
    val withLabels: Boolean = false,
    val withDueDate: Boolean = false,
    val moveCardsToLeftStack: Boolean = false,
    val restoreArchivedCards: Boolean = false
)

@Serializable
data class AddAclRequest(
    val type: Int,
    val participant: String,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false
)
