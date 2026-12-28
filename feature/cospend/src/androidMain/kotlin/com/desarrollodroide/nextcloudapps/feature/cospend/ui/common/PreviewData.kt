package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.BillFormUiState
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAccess
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft

/** What the previews show. */
internal object PreviewData {

    val trip = CospendProject(
        id = "trip",
        name = "Alpine Lakes",
        currency = "€",
        members = listOf(
            CospendMember(1, "Ana", color = 0x4F7F5A), CospendMember(2, "Beto", color = 0xB0563C),
            CospendMember(3, "Lena", weight = 2.0, color = 0x5B62A8)
        ),
        categories = listOf(CospendLabel(1, "Food", "🍕", 0xD98C3F), CospendLabel(2, "Transport", "🚕", 0x6F9FD8)),
        access = CospendAccess.ADMIN,
        balances = mapOf(1L to 52.5, 2L to -12.5, 3L to -40.0),
        totalSpent = 98.0,
        billCount = 2,
        binCount = 1,
        myMemberId = 1,
        isRead = true
    )

    val dinner = CospendBill(
        id = 1, projectId = "trip", what = "Dinner by the lake", amount = 80.0, payerId = 1, owerIds = listOf(1, 2, 3),
        timestamp = 1_783_929_845, comment = "With wine", categoryId = 1
    )

    private val taxi = CospendBill(
        id = 2, projectId = "trip", what = "Taxi", amount = 18.0, payerId = 2, owerIds = listOf(1, 2),
        timestamp = 1_783_920_000, categoryId = 2, isPending = true
    )

    val state = CospendUiState(
        isLoading = false,
        isRead = true,
        projects = listOf(trip, CospendProject("flat", "Flat", myMemberId = 1, members = trip.members.take(2))),
        openProjectId = "trip",
        bills = listOf(dinner, taxi),
        bin = listOf(dinner.copy(id = 3, what = "Ferry", isInBin = true)),
        pendingCount = 1
    )

    val form = BillFormUiState(
        isReady = true, project = trip, draft = dinner.toDraft().copy(amount = 84.0), original = dinner.toDraft()
    )
}
