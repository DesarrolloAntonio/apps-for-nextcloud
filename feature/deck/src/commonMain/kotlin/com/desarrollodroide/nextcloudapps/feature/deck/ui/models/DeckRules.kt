package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Permissions

/** What the server keeps is when it was marked, or nothing. */
val Card.isDone: Boolean
    get() = !done.isNullOrEmpty()

/** Whoever manages a board can change its cards too, even without the permission to edit. */
val Permissions.canEditCards: Boolean
    get() = edit || manage

/** And decide who else is on it. */
val Permissions.canShareBoard: Boolean
    get() = share || manage
