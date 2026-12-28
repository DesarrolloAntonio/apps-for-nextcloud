package com.desarrollodroide.nextcloudapps.domain.usecase.cospend

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.FakeCospendRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAccess
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.UserFacing
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ManageBillsUseCaseTest {

    private val repository = FakeCospendRepository()
    private val useCase = ManageBillsUseCase(repository)
    private val account = NextcloudAccount("1", "https://cloud.example.org", "ana", appPassword = "x")
    private val project = CospendProject(
        "trip", "Trip", access = CospendAccess.PARTICIPANT, maxComment = 10,
        members = listOf(CospendMember(1, "Ana"), CospendMember(2, "Beto", isActive = false))
    )
    private val taxi = CospendBillDraft(what = "Taxi", amount = 10.0, payerId = 1, owerIds = listOf(1, 2))

    private suspend fun messageOf(
        draft: CospendBillDraft, before: CospendBillDraft? = null, project: CospendProject = this.project
    ) =
        ((useCase.save(account, project, draft, before).exceptionOrNull() as? UserFacing)?.text as? UiText.Of)?.message

    @Test
    fun `what the server would refuse is said before`() = runTest {
        assertEquals(UiMessage.EXPENSE_AMOUNT_REQUIRED, messageOf(taxi.copy(amount = null)))
        assertEquals(UiMessage.EXPENSE_AMOUNT_REQUIRED, messageOf(taxi.copy(amount = Double.NaN)))
        assertEquals(UiMessage.EXPENSE_PAYER_REQUIRED, messageOf(taxi.copy(payerId = null)))
        assertEquals(UiMessage.EXPENSE_PAYER_REQUIRED, messageOf(taxi.copy(payerId = 99)))
        assertEquals(UiMessage.EXPENSE_OWERS_REQUIRED, messageOf(taxi.copy(owerIds = emptyList())))
        assertEquals(UiMessage.TEXT_TOO_LONG, messageOf(taxi.copy(what = "x".repeat(301))))
        assertEquals(UiMessage.TEXT_TOO_LONG, messageOf(taxi.copy(comment = "x".repeat(11))))
        assertEquals(UiMessage.PROJECT_NOT_ALLOWED, messageOf(taxi, project = project.copy(access = CospendAccess.VIEWER)))
        assertTrue(repository.added.isEmpty())
    }

    @Test
    fun `an expense without a name or a refund is as good as any other`() = runTest {
        assertEquals(7, useCase.save(account, project, taxi.copy(what = "  ", amount = -5.0)).getOrThrow())
        assertEquals(taxi.copy(what = "", amount = -5.0), repository.added.single())
    }

    @Test
    fun `what was already there is not a reason not to save the rest`() = runTest {
        // Written with another version, or paid by someone who has been deleted since.
        val before = taxi.copy(id = 3, payerId = 99, comment = "x".repeat(50))
        val draft = before.copy(amount = 12.0)
        assertEquals(3, useCase.save(account, project, draft, before).getOrThrow())
        assertEquals(draft to before, repository.changed.single())
        assertEquals(UiMessage.TEXT_TOO_LONG, messageOf(before.copy(comment = "y".repeat(50)), before))
    }

    @Test
    fun `the spaces that the form takes away are not a change`() = runTest {
        val before = taxi.copy(id = 3, what = " Taxi ", comment = "late\n")
        useCase.save(account, project, before, before)
        val (draft, base) = repository.changed.single()
        assertEquals(base, draft)
    }
}
