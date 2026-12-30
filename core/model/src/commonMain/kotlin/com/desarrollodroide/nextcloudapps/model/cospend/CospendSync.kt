package com.desarrollodroide.nextcloudapps.model.cospend

/** Whether the server can be used. */
enum class CospendAvailability { AVAILABLE, NOT_INSTALLED, SERVER_TOO_OLD }

/** Why a change needs the user. */
enum class CospendProblem {
    /** It also changed on the server: [CospendAttention.fields] is what. */
    CLASH,

    /** Someone moved the expense to the bin. */
    IN_BIN,

    /** Someone deleted the expense for good. */
    ERASED,

    /** The server does not take it. */
    REFUSED,

    /** The user cannot write in the project, or not that. */
    NOT_ALLOWED,

    /** The server fails every time. */
    STUCK,

    /** The project is not there for the user any more, with all the changes that are waiting in it. */
    PROJECT_GONE,
}

enum class CospendField { WHAT, COMMENT, AMOUNT, PAYER, OWERS }

/** What can be done with it. Which ones make sense depends on the [CospendProblem]. */
enum class CospendAnswer { MINE, SERVER, BOTH, PUT_BACK, ADD_AGAIN, RETRY, DISCARD }

/**
 * A change that could not go up on its own. Nothing is lost while it waits.
 *
 * @property ref tells it from the others.
 * @property mine the expense as it is on this device; null for [CospendProblem.PROJECT_GONE].
 * @property server the expense as the server has it, if it does.
 * @property fields what is different on each side.
 * @property reason what the server said, in the language of the user.
 * @property count how many changes there are in it.
 */
data class CospendAttention(
    val ref: String,
    val problem: CospendProblem,
    val projectId: String,
    val projectName: String,
    val mine: CospendBill? = null,
    val server: CospendBill? = null,
    val fields: Set<CospendField> = emptySet(),
    val reason: String? = null,
    val count: Int = 1,
) {
    /** Two comments can be put one after the other. Two amounts cannot. */
    val canKeepBoth: Boolean get() = problem == CospendProblem.CLASH && fields == setOf(CospendField.COMMENT)
}
