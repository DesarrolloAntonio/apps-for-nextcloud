package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlin.test.Test
import kotlin.test.assertEquals

class AssignedUserMappersTest {

    @Test
    fun `test AssignedUserEntity toDomain mapping`() {
        val entity = AssignedUserEntity(
            id = 1,
            cardId = 100,
            participantUid = "user123",
            participantDisplayName = "Test User",
            participantPrimaryKey = "pk123"
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.participantPrimaryKey, domain.participant.primaryKey)
        assertEquals(entity.participantUid, domain.participant.uid)
        assertEquals(entity.participantDisplayName, domain.participant.displayname)
        assertEquals(entity.cardId, domain.cardId)
    }

    @Test
    fun `test AssignedUser toEntity mapping`() {
        val assignedUser = AssignedUser(
            id = 2,
            participant = Owner(
                primaryKey = "pk456",
                uid = "user456",
                displayname = "Another User"
            ),
            cardId = 200
        )

        val entity = assignedUser.toEntity()

        assertEquals(assignedUser.id, entity.id)
        assertEquals(assignedUser.cardId, entity.cardId)
        assertEquals(assignedUser.participant.uid, entity.participantUid)
        assertEquals(assignedUser.participant.displayname, entity.participantDisplayName)
        assertEquals(assignedUser.participant.primaryKey, entity.participantPrimaryKey)
    }

    @Test
    fun `test roundtrip AssignedUser to Entity and back to Domain`() {
        val originalAssignedUser = AssignedUser(
            id = 5,
            participant = Owner(
                primaryKey = "pk789",
                uid = "user789",
                displayname = "Third User"
            ),
            cardId = 300
        )

        val entity = originalAssignedUser.toEntity()
        val roundtrippedAssignedUser = entity.toDomain()

        assertEquals(originalAssignedUser.id, roundtrippedAssignedUser.id)
        assertEquals(originalAssignedUser.participant.primaryKey, roundtrippedAssignedUser.participant.primaryKey)
        assertEquals(originalAssignedUser.participant.uid, roundtrippedAssignedUser.participant.uid)
        assertEquals(originalAssignedUser.participant.displayname, roundtrippedAssignedUser.participant.displayname)
        assertEquals(originalAssignedUser.cardId, roundtrippedAssignedUser.cardId)
    }

    @Test
    fun `test AssignedUser with special characters in displayname`() {
        val assignedUser = AssignedUser(
            id = 10,
            participant = Owner(
                primaryKey = "pk_special",
                uid = "user_special",
                displayname = "José García 中文"
            ),
            cardId = 400
        )

        val entity = assignedUser.toEntity()
        val domain = entity.toDomain()

        assertEquals("José García 中文", domain.participant.displayname)
    }
}
