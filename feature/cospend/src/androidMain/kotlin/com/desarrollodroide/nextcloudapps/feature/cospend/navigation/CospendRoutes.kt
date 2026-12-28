package com.desarrollodroide.nextcloudapps.feature.cospend.navigation

import android.net.Uri

object CospendRoutes {
    internal const val PROJECT_ID = "projectId"
    internal const val BILL_ID = "billId"
    internal const val COPY_OF = "copyOf"

    const val GRAPH = "cospend_graph"
    const val MAIN = "cospend_main"
    const val PROJECT = "cospend_project/{$PROJECT_ID}"
    const val BILL = "cospend_bill/{$PROJECT_ID}/{$BILL_ID}"
    const val BILL_FORM = "cospend_bill_form/{$PROJECT_ID}?$BILL_ID={$BILL_ID}&$COPY_OF={$COPY_OF}"
    const val BIN = "cospend_bin/{$PROJECT_ID}"

    // The id of a project is a text that someone chose, or a number.
    fun project(projectId: String) = "cospend_project/${Uri.encode(projectId)}"
    fun bill(projectId: String, billId: Long) = "cospend_bill/${Uri.encode(projectId)}/$billId"
    fun bin(projectId: String) = "cospend_bin/${Uri.encode(projectId)}"

    /** Without an id it is the form of a new expense, which can start as a copy of another one. */
    fun billForm(projectId: String, billId: Long? = null, copyOf: Long? = null) =
        "cospend_bill_form/${Uri.encode(projectId)}?$BILL_ID=${billId ?: 0}&$COPY_OF=${copyOf ?: 0}"
}
