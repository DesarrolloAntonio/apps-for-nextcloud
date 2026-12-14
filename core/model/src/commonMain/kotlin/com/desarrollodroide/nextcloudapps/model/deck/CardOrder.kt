package com.desarrollodroide.nextcloudapps.model.deck

/**
 * The order of the cards inside a list: `order`, and on a tie, by id, with the ones that do not yet
 * have a server id (temporary, negative) at the END.
 *
 * A card created offline carries the same `order` as the last one in the list. Sorting only by
 * `order`, the tie was decided by the id: the temporary one (negative) put it FIRST, and when its
 * real id arrived on sync it went last, so the card jumped around in front of the user.
 * The server breaks ties by id, so a newly created card goes last: here too, from the start.
 */

val cardBoardOrder: Comparator<Card> = compareBy({ it.order }, { if (it.id < 0) 1 else 0 }, { if (it.id < 0) -it.id else it.id })
