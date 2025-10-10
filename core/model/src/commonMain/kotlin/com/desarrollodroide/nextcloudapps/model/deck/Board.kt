package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.ExperimentalTime

@Serializable
data class Board(
    val id: Int,
    val title: String,
    val owner: Owner,
    val color: String,
    val archived: Boolean = false,
    val labels: List<Label> = emptyList(),
    val acl: List<AclRule> = emptyList(),
    val permissions: Permissions,
    val users: List<Owner> = emptyList(),
    val shared: Int = 0,
    val stacks: List<Stack> = emptyList(),
    val deletedAt: Int = 0,
    val lastModified: Long, // Unix timestamp - represents actual last modification time
    val settings: BoardSettings = BoardSettings(),
    @SerialName("ETag")
    val etag: String? = null,
    // Sync status indicates whether lastModified is from server or local
    val syncStatus: SyncStatus? = null
) {
    companion object {
        /**
         * Creates a local board for offline usage
         */
        @OptIn(ExperimentalTime::class)
        fun createLocal(title: String, color: String): Board {
            val currentTime = kotlin.time.Clock.System.now().epochSeconds
            return Board(
                id = -currentTime.toInt(),
                title = title,
                color = color,
                owner = Owner("", "", ""),
                archived = false,
                permissions = Permissions(true, true, true, true),
                lastModified = currentTime,
                etag = null
            )
        }
    }
}

@Serializable
data class BoardSettings(
    @SerialName("notify-due")
    val notifyDue: String = "off", // "off", "assigned", "all"
    val calendar: Boolean = false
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
data class AclRule(
    val id: Int,
    val participant: Owner,
    val type: Int, // 0: User, 1: Group, 7: Circle
    val boardId: Int,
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
    val type: Int, // 0: User, 1: Group, 7: Circle
    val participant: String,
    val permissionEdit: Boolean = false,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false
)
