package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import net.no_12.stempler.location.MapCamera
import net.no_12.stempler.location.TileKey

class MapCameraTest {

    private val camera = MapCamera(50.0, 8.0, 15.3)

    @Test
    fun `position and offset match`() {
        val (latitude, longitude) = camera.positionAt(300.0, -200.0)
        assertTrue(latitude > 50.0 && longitude > 8.0)
        val (x, y) = camera.offsetOf(latitude, longitude)
        assertEquals(300.0, x, 1e-3)
        assertEquals(-200.0, y, 1e-3)
    }

    @Test
    fun `zooming keeps the position between the fingers`() {
        val before = camera.positionAt(300.0, -200.0)
        val zoomed = camera.zoomedBy(3.0, 300.0, -200.0)
        val after = zoomed.positionAt(300.0, -200.0)
        assertTrue(zoomed.zoom > 16.8)
        assertEquals(before.first, after.first, 1e-7)
        assertEquals(before.second, after.second, 1e-7)
    }

    @Test
    fun `zoom is limited and the map repeats beyond the date line`() {
        assertEquals(MapCamera.MAX_ZOOM, camera.zoomedBy(1e6).zoom, 0.0)
        assertEquals(MapCamera.MAX_TILE_ZOOM, camera.zoomedBy(1e6).tileZoom)
        assertEquals(MapCamera.MIN_ZOOM, camera.zoomedBy(1e-6).zoom, 0.0)
        assertTrue(MapCamera(0.0, 179.9, 10.0).movedBy(-500.0, 0.0).longitude < 0)
    }

    @Test
    fun `tiles cover the whole map without gaps`() {
        val tiles = camera.visibleTiles(1080, 1800)
        assertTrue(tiles.minOf { it.left } <= 0 && tiles.maxOf { it.left + it.size } >= 1080)
        assertTrue(tiles.minOf { it.top } <= 0 && tiles.maxOf { it.top + it.size } >= 1800)
        assertTrue(tiles.all { it.size in 256.0..512.0 })
        assertEquals(tiles.size, tiles.map { it.key }.distinct().size)
        // At low zoom levels the world repeats
        val world = MapCamera(0.0, 0.0, 0.0).visibleTiles(1080, 200)
        assertEquals(setOf(TileKey(0, 0, 0)), world.map { it.key }.toSet())
        assertTrue(world.size > 1)
    }
}
