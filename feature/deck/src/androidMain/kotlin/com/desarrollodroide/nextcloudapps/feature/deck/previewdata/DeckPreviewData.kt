package com.desarrollodroide.nextcloudapps.feature.deck.previewdata

import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.UpcomingCardsUiState
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.ExtendedData
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
internal object DeckPreviewData {

    /** The dates of the cards are counted from today: with fixed ones, all of them would end up being overdue. */
    private fun inDays(days: Int): String = (Clock.System.now() + days.days).toString()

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

    val owners = listOf(sampleOwner, sampleOwner2, sampleOwner3)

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

    val sampleBoard = Board(
        id = 1,
        title = "Project Planning",
        owner = sampleOwner,
        color = "#0082c9",
        archived = false,
        labels = listOf(sampleLabel1, sampleLabel2, sampleLabel3),
        acl = listOf(sampleAclUser, sampleAclGroup, sampleAclCircle),
        permissions = samplePermissions,
        users = owners,
        shared = 3,
        deletedAt = 0,
        lastModified = 1704067200,
        etag = "etag123"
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
        lastModified = 1704067200,
        etag = "etag789"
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
        lastModified = 1704067200,
        createdAt = 1704067200,
        labels = listOf(sampleLabel1, sampleLabel2),
        assignedUsers = listOf(sampleAssignedUser1, sampleAssignedUser2),
        attachments = emptyList(),
        attachmentCount = 2,
        owner = "user1",
        order = 0,
        archived = false,
        done = null,
        duedate = inDays(1),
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
        lastModified = 1704067200,
        createdAt = 1704067200,
        labels = listOf(sampleLabel3),
        assignedUsers = emptyList(),
        attachments = emptyList(),
        attachmentCount = 0,
        owner = "user1",
        order = 1,
        archived = false,
        done = null,
        duedate = inDays(-3),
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
        lastModified = 1704067200,
        createdAt = 1704067200,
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

    val sampleCardDone = sampleCardSimple.copy(id = 4, title = "Choose the name", done = inDays(-1))

    val sampleCardChecklist = sampleCardSimple.copy(
        id = 5,
        title = "Shopping",
        description = "- [x] Bread\n- [x] Milk\n- [ ] Coffee",
        color = "FF7A66",
        duedate = inDays(20),
        commentsCount = 2
    )

    val sampleCardArchived = sampleCardSimple.copy(id = 6, title = "Last year's budget", archived = true)

    /** One of each thing that a card can say of itself with a color. */
    val cards = listOf(
        sampleCard,
        sampleCardOverdue,
        sampleCardSimple,
        sampleCardDone,
        sampleCardChecklist,
        sampleCardArchived
    )

    val sampleStack = Stack(
        id = 1,
        title = "To Do",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200,
        cards = listOf(sampleCard, sampleCardOverdue, sampleCardChecklist),
        order = 0,
        etag = "stack1"
    )

    val sampleStackEmpty = Stack(
        id = 2,
        title = "In Progress",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200,
        cards = emptyList(),
        order = 1,
        etag = "stack2"
    )

    val sampleStackDone = Stack(
        id = 3,
        title = "Done",
        boardId = 1,
        deletedAt = 0,
        lastModified = 1704067200,
        cards = listOf(sampleCardDone),
        order = 2,
        etag = "stack3"
    )

    val stacks = listOf(sampleStack, sampleStackEmpty, sampleStackDone)

    val upcoming = UpcomingCardsUiState(
        overdueCards = listOf(sampleCardOverdue),
        tomorrowCards = listOf(sampleCard),
        laterCards = listOf(sampleCardChecklist),
        noDueDateCards = listOf(sampleCardSimple),
        isLoading = false
    )

    val comments = listOf(
        comment(3, sampleOwner, "Done, have a look.", replyTo = comment(2, sampleOwner2, "And the logs?")),
        comment(1, sampleOwner2, "Who takes this one?")
    )

    private fun comment(id: Int, author: Owner, message: String, replyTo: Comment? = null) = Comment(
        id = id,
        objectId = 1,
        message = message,
        actorId = author.uid,
        actorType = "users",
        actorDisplayName = author.displayname.orEmpty(),
        creationDateTime = inDays(-2),
        replyTo = replyTo
    )

    val attachments = listOf(
        attachment(id = 1, name = "minutes.pdf", mimeType = "application/pdf"),
        attachment(id = 2, name = "diagram.png", mimeType = "image/png")
    )

    private fun attachment(id: Int, name: String, mimeType: String) = Attachment(
        id = id,
        cardId = 1,
        type = "file",
        data = name,
        lastModified = 1704067200,
        createdAt = 1704067200,
        createdBy = sampleOwner.uid,
        extendedData = ExtendedData(filesize = 48_000, mimetype = mimeType)
    )

    val activities = listOf(
        activity(3, "comment.svg", "Jane Smith has commented on card Implement user authentication"),
        activity(2, "change.svg", "You have moved the card from list To Do to In Progress"),
        activity(1, "add-color.svg", "You have created card Implement user authentication in list To Do on board Work")
    )

    private fun activity(id: Int, icon: String, subject: String) = Activity(
        activityId = id,
        app = "deck",
        type = "deck",
        user = sampleOwner.uid,
        subject = subject,
        objectType = "deck_card",
        objectId = 1,
        objectName = "",
        datetime = inDays(-id),
        icon = "https://cloud.example.com/$icon",
        link = ""
    )

    val pendingItems = listOf(
        PendingSyncOperation(
            id = "1",
            type = PendingSyncOperationType.BOARD_UPDATE,
            title = UiText.Raw(sampleBoard.title),
            description = UiText.Raw("Update board"),
            entityId = sampleBoard.id,
            timestamp = 1704067200
        )
    )

    val people = listOf(
        User(id = "ann", username = "ann", displayName = "Ann Lee", email = "ann@example.com"),
        User(id = "sales", username = "sales", displayName = "Sales", isGroup = true)
    )
}
