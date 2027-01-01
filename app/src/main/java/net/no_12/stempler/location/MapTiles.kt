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

/** The tile servers of OpenStreetMap are shared: cache as long as allowed, few downloads at once. */
object MapTiles {
    private const val DISK_CACHE_BYTES = 50L * 1024 * 1024

    // About 24 MB
    private val memoryCache = LruCache<TileKey, Bitmap>(96)

    private val dispatcher = Dispatchers.IO.limitedParallelism(2)

    operator fun get(key: TileKey): Bitmap? = memoryCache.get(key)

    suspend fun load(context: Context, key: TileKey) = withContext(dispatcher) {
        installDiskCache(context)
        download(key)?.let { memoryCache.put(key, it) }
        HttpResponseCache.getInstalled()?.flush()
    }

    @Synchronized
    private fun installDiskCache(context: Context) {
        if (HttpResponseCache.getInstalled() != null) return
        try {
            HttpResponseCache.install(File(context.cacheDir, "map_tiles"), DISK_CACHE_BYTES)
        } catch (e: IOException) {
            // Works without a cache as well
        }
    }

    private fun download(key: TileKey): Bitmap? = try {
        val connection = URL("https://tile.openstreetmap.org/${key.zoom}/${key.x}/${key.y}.png").openConnection() as HttpURLConnection
        try {
            // OpenStreetMap asks for a contact
            connection.setRequestProperty("User-Agent", "Stempler-App/1.0 (Android; google-play-apps@no-12.net)")
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            // Only responses that are read completely are cached
            if (connection.responseCode == 200) connection.inputStream.use { it.readBytes() }.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            else null
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        null
    }
}
