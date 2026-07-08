package com.desarrollodroide.nextcloudapps.model.deck

/**
 * A three-state field for partial card updates.
 *
 * **Why this exists (`CARD-PUT-001`).** Deck's card `PUT` is a **full replace, not a patch**:
 * `CardService::update` applies `title / stackId / type / order / duedate / startdate / color /
 * description` unconditionally, and does `if ($done !== null) setDone(..) else setDone(null)`.
 * Only `deletedAt` and `archived` are guarded. Because the client serialises with
 * `explicitNulls = false`, **any field we omit is reset server-side** — silently losing the
 * card's due date, order, done state and colour on unrelated edits (e.g. renaming it).
 *
 * The repository therefore has to send the card's *complete current state* with only the intended
 * deltas applied. A plain nullable field cannot express that, because `null` is ambiguous:
 * `null` may mean "leave the due date alone" (a title edit) or "clear the due date". This type
 * makes the distinction explicit.
 *
 * See `CardRepositoryImpl.updateCard` for the single merge point.
 */
sealed interface Patch<out T> {

    /** Leave whatever the card currently has. */
    data object Unchanged : Patch<Nothing>

    /** Assign [value]. For a nullable field, `Set(null)` means "clear it". */
    data class Set<out T>(val value: T) : Patch<T>
}

/** The patched value, or [current] when the field was left [Patch.Unchanged]. */
fun <T> Patch<T>.orElse(current: T): T = when (this) {
    is Patch.Unchanged -> current
    is Patch.Set -> value
}

/**
 * The patched value, or `null` when [Patch.Unchanged].
 *
 * Only use this for fields the **server guards** (omitting them preserves them) — today that is
 * `archived`. For every other field use [orElse] with the cached value, or the server resets it.
 */
fun <T> Patch<T>.orNull(): T? = when (this) {
    is Patch.Unchanged -> null
    is Patch.Set -> value
}
