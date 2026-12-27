package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testBoard
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlin.test.Test
import kotlin.test.assertEquals

class PeopleToAddTest {

    private fun found(name: String, isGroup: Boolean = false) =
        User(id = name, username = name, displayName = name, isGroup = isGroup)

    private fun rule(name: String, type: Int) =
        AclRule(id = 1, participant = Owner(name, name, name), type = type, boardId = 1)

    @Test
    fun `whoever is already on the board is not offered`() {
        val board = testBoard().copy(owner = Owner("ann", "ann", "Ann"), acl = listOf(rule("bob", type = 0)))

        assertEquals(listOf("carl"), listOf(found("ann"), found("bob"), found("carl")).notOn(board).map { it.username })
    }

    @Test
    fun `a group called like somebody is another one`() {
        val board = testBoard().copy(acl = listOf(rule("sales", type = 1)))
        val person = found("sales")

        assertEquals(listOf(person), listOf(person, found("sales", isGroup = true)).notOn(board))
    }
}
