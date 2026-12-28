package com.desarrollodroide.nextcloudapps.network.api.cospend

import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * The API of Cospend.
 *
 * It answers 401 both when the session is not valid and when the user cannot do something in a project. So a 401 from
 * here never closes the session: ask [userId], which only fails like that in the first case.
 *
 * Any of them can throw an [UnreadableAnswerException].
 */
interface CospendApi {

    /** The version of Cospend in the server, or null if it does not have it. */
    suspend fun version(): String?

    /** The id of the signed-in user. It is not always what they sign in with, which can be their e-mail. */
    suspend fun userId(): String

    suspend fun projects(): CospendProjects

    suspend fun project(projectId: String): CospendProjectInfo

    /**
     * The expenses of a project, or the ones of its bin.
     *
     * @param changedAfter only what changed after this moment, in seconds. Moving one to the bin does not count as a
     * change.
     */
    suspend fun bills(projectId: String, changedAfter: Long? = null, inBin: Boolean = false): CospendBillsPage

    /** The ones in the bin are there too. */
    suspend fun bill(projectId: String, billId: Long): CospendBillAnswer

    /**
     * Returns its id. Asking twice makes two: there is nothing in the server to tell that it is the same one.
     *
     * @throws CospendRefusedException if the server does not take it.
     */
    suspend fun createBill(projectId: String, bill: CospendBillFields): Long

    /**
     * Changes only the [fields] that are there, named as in [CospendBillFields]. Asking twice does no harm.
     *
     * @throws CospendRefusedException if the server does not take it, also when the expense does not exist any more.
     */
    suspend fun editBill(projectId: String, billId: Long, fields: JsonObject)

    /** Deletes for good an expense **that is in the bin**. One that is not goes to the bin. */
    suspend fun deleteBill(projectId: String, billId: Long)

    suspend fun emptyBin(projectId: String)
}

/** The server does not take what was sent. [reason] is in the language of the user, and some versions do not say it. */
class CospendRefusedException(val reason: String?) : Exception(reason)

/** What the server has of one expense. */
sealed interface CospendBillAnswer {
    class There(val row: CospendBillRow) : CospendBillAnswer

    /** It does not exist any more. */
    data object Gone : CospendBillAnswer

    /** It exists, and what it says cannot be read. */
    data object Unreadable : CospendBillAnswer
}

/** @property unreadableIds the ones that are there but could not be read: they have not been deleted. */
class CospendProjects(val projects: List<CospendProjectInfo>, val unreadableIds: Set<String> = emptySet())

/**
 * A project as the server gives it.
 *
 * @property lastChanged when its expenses last changed, in seconds. Its members and categories change without it.
 * @property balance what each member gets back or owes.
 */
@Serializable
data class CospendProjectInfo(
    val id: String,
    val name: String = "",
    val currency: String = "",
    val lastChanged: Long = 0,
    val isDeletionDisabled: Boolean = false,
    val isArchived: Boolean = false,
    val accessLevel: Int = 0,
    val members: List<CospendMember> = emptyList(),
    val categories: List<CospendLabel> = emptyList(),
    val paymentModes: List<CospendLabel> = emptyList(),
    val balance: Map<Long, Double> = emptyMap(),
    val billCount: Int = 0,
    val binCount: Int = 0,
    val totalSpent: Double = 0.0,
)

/**
 * @property allIds every expense of the project, also the ones that did not change.
 * @property unreadableIds the ones that changed but could not be read.
 * @property timestamp the clock of the server, to ask for the changes since.
 */
class CospendBillsPage(
    val bills: List<CospendBillRow>,
    val allIds: Set<Long>,
    val timestamp: Long,
    val unreadableIds: Set<Long> = emptySet(),
)

/** @property lastChanged when it was created or last edited, by the clock of the server and in seconds. */
class CospendBillRow(val id: Long, val fields: CospendBillFields, val lastChanged: Long = 0)

/**
 * What an expense says, with the names that the server takes when creating and editing. They are not the ones it
 * answers.
 *
 * @property payedFor the ids of who it is for, separated by commas and in order.
 * @property repeat `n` for no.
 * @property deleted 1 if it is in the bin.
 */
@Serializable
data class CospendBillFields(
    val what: String = "",
    val comment: String = "",
    val amount: Double = 0.0,
    val payer: Long = 0,
    val payedFor: String = "",
    val timestamp: Long = 0,
    val categoryId: Long = 0,
    val paymentModeId: Long = 0,
    val repeat: String = NO_REPEAT,
    val repeatAllActive: Int = 0,
    val repeatUntil: String = "",
    val repeatFreq: Int = 1,
    val deleted: Int = 0,
) {
    val owerIds: List<Long> get() = payedFor.split(',').mapNotNull { it.toLongOrNull() }

    companion object {
        const val NO_REPEAT = "n"

        fun payedFor(owerIds: List<Long>): String = owerIds.sorted().joinToString(",")
    }
}
