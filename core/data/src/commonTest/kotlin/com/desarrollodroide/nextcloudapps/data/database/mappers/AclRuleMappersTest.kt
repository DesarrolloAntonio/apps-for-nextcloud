package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlin.test.Test
import kotlin.test.assertEquals

class AclRuleMappersTest {

    @Test
    fun `test AclRuleEntity toDomain mapping`() {
        val entity = AclRuleEntity(
            id = 1,
            boardId = 10,
            participantPrimaryKey = "pk123",
            participantUid = "user123",
            participantDisplayname = "Test User",
            participantType = null,
            type = 0,
            permissionEdit = true,
            permissionShare = false,
            permissionManage = true,
            owner = false
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.participantPrimaryKey, domain.participant.primaryKey)
        assertEquals(entity.participantUid, domain.participant.uid)
        assertEquals(entity.participantDisplayname, domain.participant.displayname)
        assertEquals(entity.type, domain.type)
        assertEquals(entity.boardId, domain.boardId)
        assertEquals(entity.permissionEdit, domain.permissionEdit)
        assertEquals(entity.permissionShare, domain.permissionShare)
        assertEquals(entity.permissionManage, domain.permissionManage)
        assertEquals(entity.owner, domain.owner)
    }

    @Test
    fun `test AclRule toEntity mapping`() {
        val aclRule = AclRule(
            id = 2,
            participant = Owner(
                primaryKey = "pk456",
                uid = "user456",
                displayname = "Another User"
            ),
            type = 1,
            boardId = 20,
            permissionEdit = false,
            permissionShare = true,
            permissionManage = false,
            owner = true
        )

        val entity = aclRule.toEntity()

        assertEquals(aclRule.id, entity.id)
        assertEquals(aclRule.boardId, entity.boardId)
        assertEquals(aclRule.participant.primaryKey, entity.participantPrimaryKey)
        assertEquals(aclRule.participant.uid, entity.participantUid)
        assertEquals(aclRule.participant.displayname, entity.participantDisplayname)
        assertEquals(aclRule.type, entity.type)
        assertEquals(aclRule.permissionEdit, entity.permissionEdit)
        assertEquals(aclRule.permissionShare, entity.permissionShare)
        assertEquals(aclRule.permissionManage, entity.permissionManage)
        assertEquals(aclRule.owner, entity.owner)
    }

    @Test
    fun `test roundtrip AclRule to Entity and back to Domain`() {
        val originalAclRule = AclRule(
            id = 5,
            participant = Owner(
                primaryKey = "pk789",
                uid = "user789",
                displayname = "Third User"
            ),
            type = 2,
            boardId = 30,
            permissionEdit = true,
            permissionShare = true,
            permissionManage = true,
            owner = false
        )

        val entity = originalAclRule.toEntity()
        val roundtrippedAclRule = entity.toDomain()

        assertEquals(originalAclRule.id, roundtrippedAclRule.id)
        assertEquals(originalAclRule.participant.primaryKey, roundtrippedAclRule.participant.primaryKey)
        assertEquals(originalAclRule.participant.uid, roundtrippedAclRule.participant.uid)
        assertEquals(originalAclRule.participant.displayname, roundtrippedAclRule.participant.displayname)
        assertEquals(originalAclRule.type, roundtrippedAclRule.type)
        assertEquals(originalAclRule.boardId, roundtrippedAclRule.boardId)
        assertEquals(originalAclRule.permissionEdit, roundtrippedAclRule.permissionEdit)
        assertEquals(originalAclRule.permissionShare, roundtrippedAclRule.permissionShare)
        assertEquals(originalAclRule.permissionManage, roundtrippedAclRule.permissionManage)
        assertEquals(originalAclRule.owner, roundtrippedAclRule.owner)
    }

    @Test
    fun `test AclRule with all permissions false`() {
        val aclRule = AclRule(
            id = 10,
            participant = Owner("pk", "uid", "name"),
            type = 0,
            boardId = 40,
            permissionEdit = false,
            permissionShare = false,
            permissionManage = false,
            owner = false
        )

        val entity = aclRule.toEntity()
        val domain = entity.toDomain()

        assertEquals(false, domain.permissionEdit)
        assertEquals(false, domain.permissionShare)
        assertEquals(false, domain.permissionManage)
        assertEquals(false, domain.owner)
    }
}
