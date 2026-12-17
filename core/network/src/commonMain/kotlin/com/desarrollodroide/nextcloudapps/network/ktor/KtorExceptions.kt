package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.HttpException

/**
 * The server answered and said **no** to this request: 403, no permission.
 *
 * It exists to tell this apart from "the server could not be reached", which is what triggers offline mode.
 * Both arrive as an exception in the same `catch`, but they are **not handled the same way**: with no network
 * the write is stored as pending and retried; if the server rejects it for lack of permissions (creating a
 * column on a shared board with `edit` but not `manage`, for example), retrying will **never** work and
 * queueing it would leave it pending forever, with no notice to the user.
 */
// ONLY the 403. A 401 says nothing about this write: it says the session is no longer valid (revoked or expired
// app password), and the global dialog, which promises "Nothing on this device is deleted", tells the user.
// Treated as a rejection it would do the opposite: Notes would mark the note READ-ONLY — forever, since the
// list cannot unmark it — and drop what was written, and the Deck drain would drop labels set offline. With a
// 401 the write waits in the queue, as when offline, and goes up as soon as the user signs in again.
fun Throwable.isAuthorizationFailure(): Boolean =
    this is HttpException && statusCode == 403

/**
 * Did the server REJECT the request, as opposed to not having been reachable?
 *
 * A client rejection (4xx) is not fixed by retrying: queueing it as a pending change only serves to tell the user
 * "saved" about something that will never be saved. The session (401, see [isAuthorizationFailure]), a timeout, a file
 * locked for a moment and too many requests go away by themselves, so they deserve the offline queue just like a
 * network failure.
 *
 * 5xx are also queued: the server is unwell at that moment, but the request was valid.
 */
fun Throwable.isServerRejection(): Boolean =
    this is HttpException && statusCode in 400..499 && statusCode !in setOf(401, 408, 423, 429)
