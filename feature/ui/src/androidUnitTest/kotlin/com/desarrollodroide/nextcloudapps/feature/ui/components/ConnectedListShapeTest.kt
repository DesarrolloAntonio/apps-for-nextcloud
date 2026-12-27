package com.desarrollodroide.nextcloudapps.feature.ui.components

import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition.Bottom
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition.Middle
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition.Single
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition.Top
import kotlin.test.Test
import kotlin.test.assertEquals

class ConnectedListShapeTest {

    private fun group(count: Int) = List(count) { positionOf(it, count) }

    @Test
    fun `an item on its own has all its corners round`() = assertEquals(listOf(Single), group(1))

    @Test
    fun `with two there is nothing in the middle`() = assertEquals(listOf(Top, Bottom), group(2))

    @Test
    fun `only the ends of a group are round`() = assertEquals(listOf(Top, Middle, Middle, Bottom), group(4))
}
