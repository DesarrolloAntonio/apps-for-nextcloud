package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * Keeps what arrives late from being saved when the user has already signed out.
 *
 * Signing out empties the tables, and a download may be waiting for the server right then. It is not waited for, which
 * could take a minute: whoever is going to ask the server for something calls [begin] first, and writes what comes with
 * [Session.save], which does nothing once the tables have been emptied.
 *
 * Each module has one, the same for everything in it that saves what the server sends:
 *
 * ```
 * val session = guard.begin()
 * val notes = api.getNotes()
 * session.save { dao.replaceAll(notes) }
 * ```
 */
class SignOutGuard {
    /** Between saving and emptying. It is never held while waiting for the server. */
    private val saving = Mutex()

    @Volatile
    private var timesCleared = 0

    /** Before asking the server for anything: later, it would not be known that the session was another one. */
    fun begin(): Session = Session(timesCleared)

    /** Empties the tables, and whatever else there is of the account. What began before does not save any more. */
    suspend fun clear(empty: suspend () -> Unit) = saving.withLock {
        timesCleared++
        empty()
    }

    inner class Session internal constructor(private val number: Int) {
        val isOver: Boolean get() = number != timesCleared

        /** Stops whoever is working for a session that is over, as if the screen that asked for it had been closed. */
        fun ensureOpen() {
            if (isOver) throw CancellationException("The session has been closed")
        }

        /** Runs [write], unless the session is over: then it stops, as [ensureOpen]. */
        suspend fun <T> save(write: suspend () -> T): T = saving.withLock {
            ensureOpen()
            write()
        }
    }
}
