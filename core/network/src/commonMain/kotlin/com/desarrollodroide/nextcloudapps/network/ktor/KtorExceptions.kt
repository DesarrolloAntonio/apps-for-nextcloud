package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.HttpException

/**
 * Thrown when a write is rejected because the server's copy changed since the
 * client last synced (e.g. HTTP 412 Precondition Failed on a note update).
 * Carries a user-facing message; the caller decides how to resolve it.
 */
class ConflictException(
    override val message: String
) : Exception(message)

/**
 * The server answered and said **no**: 401 (not authenticated) or 403 (no permission).
 *
 * It exists to tell this apart from "the server could not be reached", which is what triggers
 * offline mode. Both arrive as an exception in the same `catch`, but they are **not handled the
 * same way**: with no network the write is stored as pending and retried; if the server rejected
 * it for lack of permissions, retrying will **never** work and queueing it only leaves junk in
 * the queue.
 *
 * This really happened: with an account that has `edit` but not `manage` on a shared board,
 * creating a column returned 403, `createStack` took it for "we are offline", and the column
 * stayed in `PENDING_CREATE` forever, retrying against a server that would always say no, with
 * no notice to the user.
 */
//
// ONLY the 403. A 401 says nothing about this write: it says the session is no longer valid
// (revoked or expired app password), and that is reported by the global dialog, which promises
// "Nothing on this device is deleted". Treating it as a rejection did the opposite: Notes marked
// the note READ-ONLY — forever, since the list cannot unmark it — and dropped what was written,
// and the Deck drain dropped labels set offline. With a 401 the write waits in the queue, as
// when offline, and goes up as soon as the user signs in again.
fun Throwable.isAuthorizationFailure(): Boolean =
    this is HttpException && statusCode == 403