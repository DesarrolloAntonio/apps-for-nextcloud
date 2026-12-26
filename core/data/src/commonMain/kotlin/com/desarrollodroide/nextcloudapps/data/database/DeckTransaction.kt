package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

/** All of [block] is written, or nothing is: the app can die between two writes. */
internal suspend fun DeckDatabase.inOneTransaction(block: suspend () -> Unit) =
    useWriterConnection { transactor -> transactor.immediateTransaction { block() } }
