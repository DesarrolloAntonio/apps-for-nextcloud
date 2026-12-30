package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapGeometryTest {

    private val castle = GeoPoint(47.5576, 10.7498)
    private val lake = GeoPoint(46.3636, 14.0938)

    @Test
    fun `everything is inside what is free`() {
        val padding = MapPadding(left = 20.0, top = 90.0, right = 20.0, bottom = 200.0)
        val camera = cameraFor(listOf(castle, lake), 412.0, 915.0, padding)!!
        listOf(castle, lake).map { camera.offsetOf(it) }.forEach {
            assertTrue(it.x + 206 in 19.9..392.1, "$it")
            assertTrue(it.y + 457.5 in 89.9..715.1, "$it")
        }
        val xs = listOf(castle, lake).map { camera.offsetOf(it).x + 206 }
        assertTrue(abs(xs.min() - 20) < 0.1 && abs(xs.max() - 392) < 0.1, "as near as it fits: $xs")
    }

    @Test
    fun `a single place does not open at the nearest zoom`() {
        val camera = cameraFor(listOf(castle), 400.0, 400.0)!!
        assertEquals(CLOSE_ZOOM, camera.zoom)
        assertTrue(abs(camera.center.latitude - castle.latitude) < 1e-9)
        assertNull(cameraFor(emptyList(), 400.0, 400.0))
    }

    @Test
    fun `a point goes to its offset and back`() {
        val camera = MapCamera(castle, 7.3)
        val back = camera.pointAt(camera.offsetOf(lake))
        assertTrue(abs(back.latitude - lake.latitude) < 1e-9 && abs(back.longitude - lake.longitude) < 1e-9)
        assertTrue(camera.offsetOf(lake).let { it.x > 0 && it.y > 0 }, "to the east and to the south")
    }

    @Test
    fun `places that overlap are joined and come apart when getting nearer`() {
        val near = GeoPoint(47.5676, 10.7598)
        val places = listOf(castle, near, lake)
        val far = cluster(places, zoom = 5.0, radius = 40.0) { it }
        assertEquals(listOf(2, 1), far.map { it.items.size })
        assertEquals(lake, far.last().single)
        assertEquals(3, cluster(places, zoom = 13.0, radius = 40.0) { it }.size)
        assertEquals(far, cluster(places, zoom = 5.3, radius = 40.0) { it }, "they do not dance during a pinch")
    }
}
