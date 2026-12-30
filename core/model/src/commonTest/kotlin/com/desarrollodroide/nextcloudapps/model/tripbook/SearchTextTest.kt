package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTextTest {
    private val all = listOf("Ávila", "Lagos de Baviera", "Lakes").map { CollectionItem(PlaceCollection(it, it), 1) }

    private fun found(query: String) = all.named(query).map { it.collection.name }

    @Test
    fun `a collection is found by a part of its name whatever its case and accents`() {
        assertEquals(listOf("Ávila"), found("avil"))
        assertEquals(listOf("Ávila", "Lagos de Baviera"), found("Avi"))
        assertEquals(listOf("Lagos de Baviera"), found(" BAVIÉRA "))
    }

    @Test
    fun `without a query they are all there in their order`() {
        assertEquals(listOf("Ávila", "Lagos de Baviera", "Lakes"), found("  "))
    }

    @Test
    fun `with no match there is none`() = assertEquals(emptyList(), found("zzz"))
}
