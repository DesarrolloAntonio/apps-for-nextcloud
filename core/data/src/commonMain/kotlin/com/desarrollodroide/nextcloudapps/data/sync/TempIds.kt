package com.desarrollodroide.nextcloudapps.data.sync

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Temporary ids for entities created offline.
 *
 * Each repository used to do `id = -Clock.System.now().epochSeconds.toInt()`. Resolution: **one
 * second**. Creating two cards in a row —or two notes, or a folder and a bookmark— within the same
 * second gave the SAME id, and since the DAOs insert with `onConflict = REPLACE`, the second one
 * **overwrote the first**: the user saw what they had just written disappear. And it is not a rare
 * case: pasting several cards in a row or typing fast is enough.
 *
 * Here the clock only gives the **seed** (in milliseconds, so two launches in the same second do
 * not collide) and from there a counter that only goes forward takes over. Within one run there
 * cannot be two equal ones, however fast they are created.
 *
 * Ids are **negative** to tell them apart from the server's, and are never `-1`, which in
 * Bookmarks means "root folder".
 */
object TempIds {

    @OptIn(ExperimentalAtomicApi::class, ExperimentalTime::class)
    private val counter = AtomicInt(
        // Modulo so negating does not overflow Int, and a minimum of 2 to leave -1 free.
        ((Clock.System.now().toEpochMilliseconds() % 2_000_000_000L).toInt()).coerceAtLeast(2)
    )

    /** A negative temporary id, unique within this run. */
    @OptIn(ExperimentalAtomicApi::class)
    fun next(): Int {
        val value = counter.fetchAndIncrement()
        // If the counter reached the Int ceiling, it goes back to a low value instead of overflowing.
        if (value >= Int.MAX_VALUE - 1) counter.store(2)
        return -value.coerceAtLeast(2)
    }

    /** Is this id from an entity that does not exist on the server yet? */
    fun isTemp(id: Int): Boolean = id < 0 && id != -1
}
