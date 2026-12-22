package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Asks for the cover images of the cards of the open board. What arrives goes to Room, which [stacks] observes. */
internal class CardImagesLoader(
    private val loadCardImages: LoadCardImagesUseCase,
    private val scope: CoroutineScope,
    private val stacks: StateFlow<List<Stack>>,
    private val boardId: StateFlow<Int?>,
    private val enabled: StateFlow<Boolean>
) {
    private val logger = Logger.withTag("CardImagesLoader")

    /** The lists being asked for, with their board: a list can be asked for again after switching boards. */
    private val loading = mutableSetOf<Pair<Int, Int>>()

    /** Asks for each list as soon as it has cards with images, even if the screen drew it before they arrived. */
    suspend fun loadAsTheyAppear() {
        stacks
            .map { stacks -> stacks.filter { it.lacksImages() }.map { it.id }.toSet() }
            .distinctUntilChanged()
            .collect { stackIds -> stackIds.forEach(::load) }
    }

    fun load(stackId: Int) {
        if (!enabled.value) return
        val boardId = boardId.value ?: return
        val stack = stacks.value.find { it.id == stackId } ?: return
        if (!stack.lacksImages() || !loading.add(boardId to stackId)) return

        scope.launch {
            loadCardImages(boardId, stackId, stack.cards)
                .onFailure { error -> logger.w { "Failed to load images for stack $stackId: ${error.message}" } }
            loading.remove(boardId to stackId)
        }
    }

    /** Another board: what was being asked for no longer matters. */
    fun reset() = loading.clear()

    private fun Stack.lacksImages(): Boolean =
        cards.any { (it.attachmentCount ?: 0) > 0 && it.attachments.isNullOrEmpty() }
}
