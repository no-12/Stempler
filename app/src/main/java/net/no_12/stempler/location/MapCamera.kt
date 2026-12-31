package net.no_12.stempler.location

import java.io.Serializable
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** Web Mercator: the world is 256 * 2^[zoom] pixels wide. Offsets are pixels from the center of the map. */
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double) : Serializable {

    val tileZoom: Int get() = floor(zoom).toInt().coerceAtMost(MAX_TILE_ZOOM)

    private val worldSize: Double get() = TILE_SIZE * 2.0.pow(zoom)

    fun offsetOf(latitude: Double, longitude: Double): Pair<Double, Double> =
        (worldX(longitude) - worldX(this.longitude)) to (worldY(latitude) - worldY(this.latitude))

    fun positionAt(x: Double, y: Double): Pair<Double, Double> {
        val longitude = (worldX(longitude) + x) / worldSize * 360.0 - 180.0
        val latitude = Math.toDegrees(atan(sinh(PI - 2.0 * PI * (worldY(latitude) + y) / worldSize)))
        return latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE) to (longitude + 180.0).mod(360.0) - 180.0
    }

    fun movedBy(x: Double, y: Double): MapCamera {
        val (latitude, longitude) = positionAt(-x, -y)
        return copy(latitude = latitude, longitude = longitude)
    }

    fun zoomedBy(factor: Double, x: Double = 0.0, y: Double = 0.0): MapCamera {
        val zoomed = copy(zoom = (zoom + log2(factor)).coerceIn(MIN_ZOOM, MAX_ZOOM))
        val (latitude, longitude) = positionAt(x, y)
        val (newX, newY) = zoomed.offsetOf(latitude, longitude)
        return zoomed.movedBy(x - newX, y - newY)
    }

    fun visibleTiles(width: Int, height: Int): List<MapTile> {
        if (width == 0 || height == 0) return emptyList()
        val tileCount = 1 shl tileZoom
        val size = worldSize / tileCount
        val left = worldX(longitude) - width / 2.0
        val top = worldY(latitude) - height / 2.0
        val rows = floor(top / size).toInt()..floor((top + height) / size).toInt()
        return (floor(left / size).toInt()..floor((left + width) / size).toInt()).flatMap { column ->
            rows.filter { it in 0 until tileCount }.map { row ->
                MapTile(TileKey(tileZoom, column.mod(tileCount), row), column * size - left, row * size - top, size)
            }
        }
    }

    private fun worldX(longitude: Double) = (longitude + 180.0) / 360.0 * worldSize

    private fun worldY(latitude: Double): Double {
        val radians = Math.toRadians(latitude)
        return (1.0 - ln(tan(radians) + 1.0 / cos(radians)) / PI) / 2.0 * worldSize
    }

    companion object {
        /** The projection is not defined beyond. */
        const val MAX_LATITUDE = 85.0
        const val MAX_TILE_ZOOM = 19
        const val MIN_ZOOM = 3.0
        const val MAX_ZOOM = 20.0
        private const val TILE_SIZE = 256.0
    }
}

data class TileKey(val zoom: Int, val x: Int, val y: Int)

data class MapTile(val key: TileKey, val left: Double, val top: Double, val size: Double)
