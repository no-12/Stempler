package net.no_12.stempler.location

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.http.HttpResponseCache
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tiles of OpenStreetMap. Its tile servers are shared, so tiles are kept on the device for as long
 * as the server allows, and only a few are downloaded at once.
 */
object MapTiles {
    private const val DISK_CACHE_BYTES = 50L * 1024 * 1024

    // About 24 MB at 256 KB per tile. LruCache is thread-safe.
    private val memoryCache = LruCache<TileKey, Bitmap>(96)

    private val dispatcher = Dispatchers.IO.limitedParallelism(2)

    /** The tile if it is already in memory. */
    operator fun get(key: TileKey): Bitmap? = memoryCache.get(key)

    /** Loads the tile into the memory. Offline nothing happens. */
    suspend fun load(context: Context, key: TileKey) = withContext(dispatcher) {
        installDiskCache(context)
        download(key)?.let { memoryCache.put(key, it) }
        HttpResponseCache.getInstalled()?.flush()
    }

    /** From then on Android stores all responses according to their HTTP headers. */
    @Synchronized
    private fun installDiskCache(context: Context) {
        if (HttpResponseCache.getInstalled() != null) return
        try {
            HttpResponseCache.install(File(context.cacheDir, "map_tiles"), DISK_CACHE_BYTES)
        } catch (e: IOException) {
            // Without space on the device the map works as well
        }
    }

    private fun download(key: TileKey): Bitmap? = try {
        val connection = URL("https://tile.openstreetmap.org/${key.zoom}/${key.x}/${key.y}.png").openConnection() as HttpURLConnection
        try {
            connection.setRequestProperty("User-Agent", "Stempler-App/1.0 (Android)")
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            // Only responses that are read completely are stored
            if (connection.responseCode == 200) connection.inputStream.use { it.readBytes() }.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            else null
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        null
    }
}
