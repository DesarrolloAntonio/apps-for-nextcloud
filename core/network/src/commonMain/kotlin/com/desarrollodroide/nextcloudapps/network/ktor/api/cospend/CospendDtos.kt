package com.desarrollodroide.nextcloudapps.network.ktor.api.cospend

import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillRow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What the server answers, with its names. The maps are read apart: an empty one comes as a list. */
@Serializable
internal class ProjectDto(
    val id: String,
    val name: String = "",
    val currencyname: String = "",
    val lastchanged: Long = 0,
    val deletiondisabled: Boolean = false,
    @SerialName("archived_ts") val archivedTs: Long = 0,
    val myaccesslevel: Int = 0,
    val categorysort: String = "",
    val paymentmodesort: String = "",
    val members: List<MemberDto> = emptyList(),
    @SerialName("nb_bills") val billCount: Int = 0,
    @SerialName("nb_trashbin_bills") val binCount: Int = 0,
    @SerialName("total_spent") val totalSpent: Double = 0.0,
)

@Serializable
internal class MemberDto(
    val id: Long,
    val name: String = "",
    val userid: String? = null,
    val weight: Double = 1.0,
    val activated: Boolean = true,
    val color: ColorDto = ColorDto(),
) {
    fun toMember() = CospendMember(
        id = id,
        name = name,
        userId = userid?.ifEmpty { null },
        weight = weight,
        isActive = activated,
        color = (color.r shl 16) or (color.g shl 8) or color.b
    )
}

@Serializable
internal class ColorDto(val r: Int = 0, val g: Int = 0, val b: Int = 0)

@Serializable
internal class LabelDto(
    val id: Long,
    val name: String = "",
    val icon: String = "",
    val color: String = "",
    val order: Int = 0,
) {
    fun toLabel() = CospendLabel(id, name, icon, color.removePrefix("#").toIntOrNull(16) ?: 0)
}

@Serializable
internal class BillDto(
    val id: Long,
    val amount: Double,
    val what: String = "",
    val comment: String = "",
    val timestamp: Long = 0,
    @SerialName("payer_id") val payerId: Long = 0,
    val owerIds: List<Long> = emptyList(),
    val repeat: String = CospendBillFields.NO_REPEAT,
    val repeatallactive: Int = 0,
    val repeatuntil: String = "",
    val repeatfreq: Int = 1,
    val categoryid: Long = 0,
    val paymentmodeid: Long = 0,
    val deleted: Int = 0,
    val lastchanged: Long = 0,
) {
    fun toRow() = CospendBillRow(
        id = id,
        lastChanged = lastchanged,
        fields = CospendBillFields(
            what = what,
            comment = comment,
            amount = amount,
            payer = payerId,
            payedFor = CospendBillFields.payedFor(owerIds),
            timestamp = timestamp,
            categoryId = categoryid,
            paymentModeId = paymentmodeid,
            repeat = repeat,
            repeatAllActive = repeatallactive,
            repeatUntil = repeatuntil,
            repeatFreq = repeatfreq,
            deleted = deleted
        )
    )
}
