package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Position of a list item within a connected / grouped list. Drives the
 * external corner-radius shape so the group reads as a single block:
 *  - [Top]    : full corners on top, tight corners on bottom (touches next)
 *  - [Middle] : tight corners all around (touches above and below)
 *  - [Bottom] : tight corners on top (touches previous), full on bottom
 *  - [Single] : full corners everywhere (no neighbours)
 */
enum class ListGroupPosition { Top, Middle, Bottom, Single }

/** Where the item [index] falls in a group of [count]. */
fun positionOf(index: Int, count: Int): ListGroupPosition = when {
    count == 1 -> ListGroupPosition.Single
    index == 0 -> ListGroupPosition.Top
    index == count - 1 -> ListGroupPosition.Bottom
    else -> ListGroupPosition.Middle
}

/**
 * Shape for a list item participating in a connected group. Mirrors what `ButtonGroupDefaults` does for buttons; M3 has
 * no public equivalent for ListItem.
 *
 * @param fullCorner outer corner radius. 28dp for top-level cards (folder rows, board cards), ~20dp for nested ones
 *   so they read as subordinate.
 */
fun connectedListItemShape(
    position: ListGroupPosition,
    fullCorner: Dp = 28.dp
): Shape {
    val tight = 4.dp
    return when (position) {
        ListGroupPosition.Top -> RoundedCornerShape(
            topStart = fullCorner, topEnd = fullCorner,
            bottomStart = tight, bottomEnd = tight
        )
        ListGroupPosition.Middle -> RoundedCornerShape(tight)
        ListGroupPosition.Bottom -> RoundedCornerShape(
            topStart = tight, topEnd = tight,
            bottomStart = fullCorner, bottomEnd = fullCorner
        )
        ListGroupPosition.Single -> RoundedCornerShape(fullCorner)
    }
}
