package com.desarrollodroide.nextcloudapps.feature.deck.previewdata

import com.desarrollodroide.nextcloudapps.model.deck.*

internal object DeckPreviewData {
    
    val sampleOwner = Owner(
        primaryKey = "user1",
        uid = "user1",
        displayname = "John Doe"
    )
    
    val sampleOwner2 = Owner(
        primaryKey = "user2",
        uid = "user2",
        displayname = "Jane Smith"
    )
    
    val sampleOwner3 = Owner(
        primaryKey = "user3",
        uid = "user3",
        displayname = "Bob Johnson"
    )
    
    val sampleAclUser = AclRule(
        id = 1,
        participant = sampleOwner2,
        type = 0, // User
        boardId = 1,
        permissionEdit = true,
        permissionShare = false,
        permissionManage = false,
        owner = false
    )
    
    val sampleAclGroup = AclRule(
        id = 2,
        participant = Owner(
            primaryKey = "developers",
            uid = "developers",
            displayname = "Developers Group"
        ),
        type = 1, // Group
        boardId = 1,
        permissionEdit = true,
        permissionShare = true,
        permissionManage = false,
        owner = false
    )
    
    val sampleAclCircle = AclRule(
        id = 3,
        participant = Owner(
            primaryKey = "project-team",
            uid = "project-team",
            displayname = "Project Team"
        ),
        type = 7, // Circle
        boardId = 1,
        permissionEdit = true,
        permissionShare = false,
        permissionManage = true,
        owner = false
    )
    
    val samplePermissions = Permissions(
        read = true,
        edit = true,
        manage = false,
        share = false
    )
    
    val samplePermissionsAdmin = Permissions(
        read = true,
        edit = true,
        manage = true,
        share = true
    )
    
    val sampleBoard = Board(
        id = 1,
        title = "Project Planning",
        owner = sampleOwner,
        color = "#0082c9",
        archived = false,
        labels = emptyList(),
        acl = listOf(sampleAclUser, sampleAclGroup, sampleAclCircle),
        permissions = samplePermissions,
        users = emptyList(),
        shared = 3,
        deletedAt = 0,
        lastModified = 1704067200,
        etag = "etag123"
    )
    
    val sampleBoardLongTitle = Board(
        id = 2,
        title = "Personal Tasks with Very Long Title That Should Be Truncated in the UI",
        owner = sampleOwner2,
        color = "#46ba61",
        archived = false,
        labels = emptyList(),
        acl = emptyList(),
        permissions = samplePermissionsAdmin,
        users = emptyList(),
        shared = 0,
        deletedAt = 0,
        lastModified = 1704067200, // Fixed timestamp for preview
        etag = "etag456"
    )
    
    val sampleBoardArchived = Board(
        id = 3,
        title = "Archived Project",
        owner = sampleOwner,
        color = "#e9322d",
        archived = true,
        labels = emptyList(),
        acl = emptyList(),
        permissions = samplePermissions,
        users = listOf(sampleOwner2, sampleOwner3),
        shared = 5,
        deletedAt = 0,
        lastModified = 1704067200, // Fixed timestamp for preview
        etag = "etag789"
    )
    
    val sampleLabel1 = Label(
        id = 1,
        title = "High Priority",
        color = "#e9322d",
        boardId = 1,
        cardId = null
    )
    
    val sampleLabel2 = Label(
        id = 2,
        title = "Backend",
        color = "#0082c9",
        boardId = 1,
        cardId = null
    )
    
    val sampleLabel3 = Label(
        id = 3,
        title = "Bug",
        color = "#ff6100",
        boardId = 1,
        cardId = null
    )
    
    val sampleLabel4 = Label(
        id = 4,
        title = "Feature",
        color = "#46ba61",
        boardId = 1,
        cardId = null
    )
    
    val sampleAssignedUser1 = AssignedUser(
        id = 1,
        participant = sampleOwner,
        cardId = 1
    )
    
    val sampleAssignedUser2 = AssignedUser(
        id = 2,
        participant = sampleOwner2,
        cardId = 1
    )
    
    val sampleCard = Card(
        id = 1,
        title = "Implement user authentication",
        description = "Add OAuth2 authentication with Nextcloud",
        stackId = 1,
        type = "plain",
        lastModified = 1704067200, // Fixed timestamp for preview
        createdAt = 1704067200, // Fixed timestamp for preview
        labels = listOf(sampleLabel1, sampleLabel2),
        assignedUsers = listOf(sampleAssignedUser1, sampleAssignedUser2),
        attachments = emptyList(),
        attachmentCount = 2,
        owner = "user1",
        order = 0,
        archived = false,
        done = null,
        duedate = "2024-12-31T23:59:59Z",
        deletedAt = 0,
        commentsUnread = 3,
        overdue = 0,
        etag = "card1"
    )
    
    val sampleCardOverdue = Card(
        id = 2,
        title = "Fix critical bug in production",
        description = null,
        stackId = 1,
        type = "plain",
        lastModified = 1704067200, // Fixed timestamp for preview
        createdAt = 1704067200, // Fixed timestamp for preview
        labels = listOf(sampleLabel3),
        assignedUsers = emptyList(),
        attachments = emptyList(),
        attachmentCount = 0,
        owner = "user1",
        order = 1,
        archived = false,
        done = null,
        duedate = "2024-01-01T23:59:59Z",
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 1,
        etag = "card2"
    )
    
    val sampleCardSimple = Card(
        id = 3,
        title = "Simple task without metadata",
        description = "Just a simple task",
        stackId = 2,
        type = "plain",
        lastModified = 1704067200, // Fixed timestamp for preview
        createdAt = 1704067200, // Fixed timestamp for preview
        labels = emptyList(),
        assignedUsers = emptyList(),
        attachments = emptyList(),
        attachmentCount = 0,
        owner = "user1",
        order = 0,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 0,
        etag = "card3"
    )
    
    val sampleStack = Stack(
        id = 1,
        title = "To Do",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200, // Fixed timestamp for preview
        cards = listOf(sampleCard, sampleCardOverdue),
        order = 0,
        etag = "stack1"
    )
    
    val sampleStackEmpty = Stack(
        id = 2,
        title = "In Progress",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200, // Fixed timestamp for preview
        cards = emptyList(),
        order = 1,
        etag = "stack2"
    )
    
    val sampleStackDone = Stack(
        id = 3,
        title = "Done",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200, // Fixed timestamp for preview
        cards = listOf(sampleCardSimple),
        order = 2,
        etag = "stack3"
    )
}
