package com.desarrollodroide.nextcloudapps.feature.deck.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class ActivityKindTest {

    private fun kindOf(image: String, sentence: String) = activityKindOf("https://cloud.example.com/$image", sentence)

    @Test
    fun `the image of the server says what happened in any language`() {
        val sentence = "Has hecho algo en la tarjeta Compra"

        assertEquals(ActivityKind.COMMENT, kindOf("core/img/actions/comment.svg", sentence))
        assertEquals(ActivityKind.ATTACHMENT, kindOf("core/img/places/files.svg", sentence))
        assertEquals(ActivityKind.LABEL, kindOf("core/img/actions/tag.svg", sentence))
        assertEquals(ActivityKind.CREATED, kindOf("apps/files/img/add-color.svg", sentence))
        assertEquals(ActivityKind.DELETED, kindOf("apps/files/img/delete-color.svg", sentence))
        assertEquals(ActivityKind.ARCHIVED, kindOf("apps/deck/img/archive.svg", sentence))
        assertEquals(ActivityKind.RESTORED, kindOf("core/img/actions/history.svg", sentence))
        assertEquals(ActivityKind.CHANGED, kindOf("apps/files/img/change.svg", sentence))
        assertEquals(ActivityKind.OTHER, kindOf("apps/deck/img/deck-dark.svg", sentence))
    }

    @Test
    fun `the image that a theme serves with a version is the same one`() {
        assertEquals(ActivityKind.COMMENT, kindOf("apps/theming/img/core/actions/comment.svg?v=8", ""))
    }

    @Test
    fun `which change it was comes from the sentence in English`() {
        fun change(sentence: String) = kindOf("apps/files/img/change.svg", sentence)

        assertEquals(ActivityKind.DUE_DATE, change("You have updated the due date of card Shopping to Monday"))
        assertEquals(ActivityKind.DESCRIPTION, change("You have updated the description of card Shopping"))
        assertEquals(ActivityKind.DONE, change("You have marked the card Shopping as done"))
        assertEquals(ActivityKind.RENAMED, change("You have renamed the card Shop to Shopping"))
        assertEquals(ActivityKind.ASSIGNED, kindOf("apps/deck/img/deck-dark.svg", "Ann has assigned the card to you"))
    }

    @Test
    fun `a card moved to the list Done has been moved`() {
        assertEquals(
            ActivityKind.MOVED,
            kindOf("apps/files/img/change.svg", "You have moved the card Shopping from list To do to Done")
        )
    }

    @Test
    fun `a word in the name of the card does not change what happened`() {
        assertEquals(
            ActivityKind.CREATED,
            kindOf("apps/files/img/add-color.svg", "You have created card Comment the due date in list To do")
        )
    }

    @Test
    fun `without an image there is still the sentence`() {
        assertEquals(ActivityKind.MOVED, activityKindOf("", "You have moved the card"))
        assertEquals(ActivityKind.OTHER, activityKindOf("", ""))
    }
}
