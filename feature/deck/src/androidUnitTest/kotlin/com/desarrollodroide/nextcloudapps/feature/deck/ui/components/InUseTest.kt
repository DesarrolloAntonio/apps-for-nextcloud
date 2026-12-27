package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testLabel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the filters offer: only the labels and the people that some card has. */
class InUseTest {

    private fun assigned(uid: String, cardId: Int) = AssignedUser(cardId, Owner(uid, uid, uid), cardId)

    private val stacks = listOf(
        testStack(
            id = 10,
            cards = listOf(
                testCard(id = 1).copy(labels = listOf(testLabel(id = 7)), assignedUsers = listOf(assigned("ann", 1))),
                testCard(id = 2)
            )
        ),
        testStack(
            id = 20,
            cards = listOf(
                testCard(id = 3).copy(
                    labels = listOf(testLabel(id = 7), testLabel(id = 8)),
                    assignedUsers = listOf(assigned("ann", 3), assigned("bob", 3))
                )
            )
        )
    )

    @Test
    fun `each label is offered once`() = assertEquals(listOf(7, 8), stacks.labelsInUse.map { it.id })

    @Test
    fun `each person is offered once`() = assertEquals(listOf("ann", "bob"), stacks.peopleInUse.map { it.uid })
}
