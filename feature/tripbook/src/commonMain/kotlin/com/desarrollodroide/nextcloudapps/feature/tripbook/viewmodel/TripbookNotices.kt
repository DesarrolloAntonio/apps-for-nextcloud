package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * What has to be told when the screen that was doing it is not there any more. [TripbookViewModel] says it, which is in
 * all of them; if Tripbook is closed too, the last one waits for it to open again.
 */
class TripbookNotices {
    private val waiting = Channel<UiText>(Channel.CONFLATED)

    /** Each one is told once. */
    val all: Flow<UiText> = waiting.receiveAsFlow()

    fun tell(text: UiText) {
        waiting.trySend(text)
    }
}
