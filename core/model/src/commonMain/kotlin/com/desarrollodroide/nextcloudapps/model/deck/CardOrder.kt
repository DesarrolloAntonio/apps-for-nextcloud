package com.desarrollodroide.nextcloudapps.model.deck

/**
 * The order of the cards inside a list: `order`, and on a tie, by id, with the ones that do not yet have a
 * server id (temporary, negative) at the END.
 *
 * A card created offline carries the same `order` as the last one in the list. With a plain tie by id, the
 * temporary one (negative) would come FIRST and then jump to the end when its real id arrives on sync. The
 * server breaks ties by id, so a newly created card goes last: here too, from the start.
 */

val cardBoardOrder: Comparator<Card> = compareBy({ it.order }, { if (it.id < 0) 1 else 0 }, { if (it.id < 0) -it.id else it.id })
