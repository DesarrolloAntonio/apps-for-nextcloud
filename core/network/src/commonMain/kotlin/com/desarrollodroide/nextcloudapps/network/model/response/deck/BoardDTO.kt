package com.desarrollodroide.nextcloudapps.network.model.response.deck

import com.desarrollodroide.nextcloudapps.network.serializer.BoardSettingsSerializer
import com.desarrollodroide.nextcloudapps.network.serializer.AclRuleDTOSerializer
import com.desarrollodroide.nextcloudapps.network.serializer.OwnerDTOSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BoardDTO(
    val id: Int,
    val title: String,
    // El servidor manda `owner` como OBJETO… salvo cuando el uid no resuelve a un usuario de
    // verdad (el propietario se dio de baja, o alguien traspasó el tablero a un uid que no existe
    // —el endpoint de traspaso no lo comprueba—): entonces manda la **cadena** suelta.
    //
    // Sin este serializador, ese único tablero reventaba la deserialización de TODA la lista y la
    // app se quedaba con la caché vieja para siempre, sin enterarse de ningún tablero nuevo
    // (medido contra el NAS el 2026-09-03). `OwnerDTOSerializer` ya existía y ya se usaba en
    // `CardDTO`; aquí faltaba.
    @Serializable(with = OwnerDTOSerializer::class)
    val owner: OwnerDTO,
    val color: String,
    val archived: Boolean = false,
    val labels: List<LabelDTO> = emptyList(),
    @Serializable(with = AclRuleDTOSerializer::class)
    val acl: List<AclRuleDTO> = emptyList(),
    val permissions: PermissionsDTO = PermissionsDTO(),
    val users: List<@Serializable(with = OwnerDTOSerializer::class) OwnerDTO> = emptyList(),
    val shared: Int = 0,
    val stacks: List<StackDTO> = emptyList(),
    val activeSessions: List<SessionDTO> = emptyList(),
    val deletedAt: Int = 0,
    val lastModified: Int,
    @Serializable(with = BoardSettingsSerializer::class)
    val settings: BoardSettingsDTO = BoardSettingsDTO(),
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class BoardSettingsDTO(
    @SerialName("notify-due")
    val notifyDue: String = "off", // "off", "assigned", "all"
    val calendar: Boolean = false
)

@Serializable
data class OwnerDTO(
    val primaryKey: String,
    val uid: String,
    val displayname: String? = null,
    val type: Int? = null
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
data class AclRuleDTO(
    val id: Int,
    @Serializable(with = OwnerDTOSerializer::class)
    val participant: OwnerDTO,
    val type: Int, // 0: User, 1: Group, 7: Circle
    val boardId: Int,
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
data class TransferBoardOwnerRequestDTO(
    val newOwner: String
)

@Serializable
data class AddAclRequestDTO(
    val type: Int, // 0: User, 1: Group, 7: Circle
    val participant: String,
    val permissionEdit: Boolean = true,
    val permissionShare: Boolean = false,
    val permissionManage: Boolean = false
)

@Serializable
data class UpdateAclRequestDTO(
    val permissionEdit: Boolean? = null,
    val permissionShare: Boolean? = null,
    val permissionManage: Boolean? = null
)
