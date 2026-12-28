package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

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
 *
 * Where what asks and what writes are far from each other, as in a queue, [during] begins for all that is done inside:
 *
 * ```
 * guard.during { uploader.upload() } // and in there, guard.save { dao.replace(note) }
 * ```
 *
 * The locks are always taken in this order: the turn of an upload, this one, the transaction. Whoever asked for this
 * one from inside a transaction would wait for somebody who is waiting for the database.
 */
class SignOutGuard {
    /** Between saving and emptying. It is never held while waiting for the server. */
    private val saving = Mutex()

    @Volatile
    private var timesCleared = 0

    /** Its own one, or what is done in a module would look as if it was done in another. */
    private val key = object : CoroutineContext.Key<Running> {}

    private class Running(
        val session: Session,
        val isSaving: Boolean,
        key: CoroutineContext.Key<Running>
    ) : AbstractCoroutineContextElement(key)

    /** Before asking the server for anything: later, it would not be known that the session was another one. */
    fun begin(): Session = Session(timesCleared)

    /** Runs [work] in [context], and what is saved in it with [save] is of the session that there is now. */
    suspend fun <T> during(context: CoroutineContext = EmptyCoroutineContext, work: suspend () -> T): T {
        // Inside another one, it is of the session that there was when that one began.
        if (currentCoroutineContext()[key] != null) return withContext(context) { work() }
        return withContext(context + Running(begin(), isSaving = false, key)) { work() }
    }

    /** [Session.save] for the session of [during]. Outside of it, nobody has waited: it is the one of now. */
    suspend fun <T> save(write: suspend () -> T): T =
        (currentCoroutineContext()[key]?.session ?: begin()).save(write)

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
        suspend fun <T> save(write: suspend () -> T): T = alone {
            ensureOpen()
            write()
        }

        /** [save] for whoever has to say how it ended all the same. @return `false` if the session is over. */
        suspend fun saveIfOpen(write: suspend () -> Unit): Boolean = alone {
            if (!isOver) write()
            !isOver
        }

        /** With nobody emptying the tables. What is saved as a part of something else already is. */
        private suspend fun <T> alone(work: suspend () -> T): T {
            if (currentCoroutineContext()[key]?.isSaving == true) return work()
            return saving.withLock { withContext(Running(this, isSaving = true, key)) { work() } }
        }
    }
}
