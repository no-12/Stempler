package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.WorkLocation
import com.example.util.parseDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.*

// About 24 MB at 256 KB per tile. LruCache is thread-safe.
private val tileMemoryCache = LruCache<String, Bitmap>(96)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationMapPickerDialog(
    location: WorkLocation,
    currentDeviceCoords: Pair<Double, Double>?,
    homeCoords: Pair<Double, Double>? = null,
    onDismiss: () -> Unit,
    onSaveCoordinates: (lat: Double, lng: Double) -> Unit
) {
    // Initial center: location coords, device coords, or Germany center (Berlin / Frankfurt)
    val initialLat = location.latitude ?: currentDeviceCoords?.first ?: 51.1657
    val initialLng = location.longitude ?: currentDeviceCoords?.second ?: 10.4515

    var centerLat by remember { mutableStateOf(initialLat) }
    var centerLng by remember { mutableStateOf(initialLng) }
    var zoom by remember { mutableStateOf(if (location.latitude != null) 15 else 11) }

    // Pin marker coordinates (starts at location or center)
    var pinLat by remember { mutableStateOf(location.latitude ?: initialLat) }
    var pinLng by remember { mutableStateOf(location.longitude ?: initialLng) }

    var latInputText by remember { mutableStateOf(String.format(Locale.US, "%.6f", pinLat)) }
    var lngInputText by remember { mutableStateOf(String.format(Locale.US, "%.6f", pinLng)) }

    // Live distance to Home
    val distanceToHomeKm = remember(pinLat, pinLng, homeCoords) {
        if (!location.isHome && homeCoords != null) {
            com.example.util.TimeUtils.calculateDistanceKm(pinLat, pinLng, homeCoords.first, homeCoords.second)
        } else null
    }

    // Redraw trigger when tiles load
    var tileCacheRevision by remember { mutableStateOf(0) }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("location_map_picker_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Standort auf Karte setzen",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Location: ${location.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (distanceToHomeKm != null) {
                                Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(
                                        text = String.format(Locale.GERMAN, "%.1f km von Home", distanceToHomeKm),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_map_dialog_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Schließen")
                    }
                }

                // Interactive Map View
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    // Map Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("location_map")
                            .onSizeChanged { mapSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    // Move center in response to pan drag
                                    val scale = 256.0 * (1 shl zoom)
                                    val curCenterWorldX = (centerLng + 180.0) / 360.0 * scale
                                    val curLatRad = Math.toRadians(centerLat)
                                    val curCenterWorldY = (1.0 - ln(tan(curLatRad) + 1.0 / cos(curLatRad)) / PI) / 2.0 * scale

                                    val newWorldX = curCenterWorldX - dragAmount.x
                                    val newWorldY = curCenterWorldY - dragAmount.y

                                    val newLng = (newWorldX / scale * 360.0) - 180.0
                                    val n = PI - 2.0 * PI * newWorldY / scale
                                    val newLat = Math.toDegrees(atan(sinh(n))).coerceIn(-85.0, 85.0)

                                    centerLat = newLat
                                    centerLng = ((newLng + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures { tapOffset ->
                                    val canvasW = size.width
                                    val canvasH = size.height
                                    val dx = tapOffset.x - canvasW / 2f
                                    val dy = tapOffset.y - canvasH / 2f

                                    val scale = 256.0 * (1 shl zoom)
                                    val curCenterWorldX = (centerLng + 180.0) / 360.0 * scale
                                    val curLatRad = Math.toRadians(centerLat)
                                    val curCenterWorldY = (1.0 - ln(tan(curLatRad) + 1.0 / cos(curLatRad)) / PI) / 2.0 * scale

                                    val tapWorldX = curCenterWorldX + dx
                                    val tapWorldY = curCenterWorldY + dy

                                    val tappedLng = ((tapWorldX / scale * 360.0) - 180.0).coerceIn(-180.0, 180.0)
                                    val n = PI - 2.0 * PI * tapWorldY / scale
                                    val tappedLat = Math.toDegrees(atan(sinh(n))).coerceIn(-85.0, 85.0)

                                    pinLat = tappedLat
                                    pinLng = tappedLng
                                    latInputText = String.format(Locale.US, "%.6f", pinLat)
                                    lngInputText = String.format(Locale.US, "%.6f", pinLng)
                                }
                            }
                    ) {
                        // Read key to observe changes
                        val _rev = tileCacheRevision
                        val canvasW = size.width
                        val canvasH = size.height

                        // Draw background styling
                        drawRect(Color(0xFFE5E7EB))

                        val scale = 256.0 * (1 shl zoom)
                        val curCenterWorldX = (centerLng + 180.0) / 360.0 * scale
                        val curLatRad = Math.toRadians(centerLat)
                        val curCenterWorldY = (1.0 - ln(tan(curLatRad) + 1.0 / cos(curLatRad)) / PI) / 2.0 * scale

                        val leftWorldX = curCenterWorldX - canvasW / 2f
                        val rightWorldX = curCenterWorldX + canvasW / 2f
                        val topWorldY = curCenterWorldY - canvasH / 2f
                        val bottomWorldY = curCenterWorldY + canvasH / 2f

                        val minTileX = floor(leftWorldX / 256.0).toInt()
                        val maxTileX = floor(rightWorldX / 256.0).toInt()
                        val minTileY = floor(topWorldY / 256.0).toInt()
                        val maxTileY = floor(bottomWorldY / 256.0).toInt()

                        val maxTileIndex = (1 shl zoom) - 1

                        for (tx in minTileX..maxTileX) {
                            for (ty in minTileY..maxTileY) {
                                if (ty in 0..maxTileIndex) {
                                    val wrappedTx = ((tx % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                                    val screenX = (tx * 256.0 - leftWorldX).toFloat()
                                    val screenY = (ty * 256.0 - topWorldY).toFloat()

                                    val cacheKey = "$zoom/$wrappedTx/$ty"
                                    val cachedBitmap = tileMemoryCache.get(cacheKey)

                                    if (cachedBitmap != null && !cachedBitmap.isRecycled) {
                                        drawImage(
                                            image = cachedBitmap.asImageBitmap(),
                                            dstOffset = IntOffset(screenX.toInt(), screenY.toInt()),
                                            dstSize = IntSize(256, 256)
                                        )
                                    } else {
                                        // Draw subtle grid placeholder while tile loads
                                        drawRect(
                                            color = Color(0xFFF3F4F6),
                                            topLeft = Offset(screenX, screenY),
                                            size = androidx.compose.ui.geometry.Size(256f, 256f)
                                        )
                                        drawRect(
                                            color = Color(0xFFE5E7EB),
                                            topLeft = Offset(screenX, screenY),
                                            size = androidx.compose.ui.geometry.Size(256f, 256f),
                                            style = Stroke(width = 1f)
                                        )
                                    }
                                }
                            }
                        }

                        // Calculate pin screen position
                        val pinWorldX = (pinLng + 180.0) / 360.0 * scale
                        val pinLatRad = Math.toRadians(pinLat)
                        val pinWorldY = (1.0 - ln(tan(pinLatRad) + 1.0 / cos(pinLatRad)) / PI) / 2.0 * scale

                        val pinScreenX = (pinWorldX - leftWorldX).toFloat()
                        val pinScreenY = (pinWorldY - topWorldY).toFloat()

                        // Draw Pin shadow
                        drawCircle(
                            color = Color(0x44000000),
                            radius = 8.dp.toPx(),
                            center = Offset(pinScreenX, pinScreenY + 2.dp.toPx())
                        )
                        // Draw Pin Head & Stem
                        drawCircle(
                            color = Color(0xFFDC2626), // Crisp red marker
                            radius = 12.dp.toPx(),
                            center = Offset(pinScreenX, pinScreenY - 14.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 5.dp.toPx(),
                            center = Offset(pinScreenX, pinScreenY - 14.dp.toPx())
                        )
                    }

                    // Loads the tiles of the visible area, restarts only when that area changes
                    val visibleTiles by remember {
                        derivedStateOf { visibleTiles(centerLat, centerLng, zoom, mapSize) }
                    }
                    LaunchedEffect(visibleTiles) {
                        visibleTiles.filter { tileMemoryCache.get(it) == null }.forEach { key ->
                            val bitmap = withContext(Dispatchers.IO) { downloadTile(key) }
                            if (bitmap != null) {
                                tileMemoryCache.put(key, bitmap)
                                tileCacheRevision++
                            }
                        }
                    }

                    // Attribution is required by the OpenStreetMap licence
                    val uriHandler = LocalUriHandler.current
                    Text(
                        text = "© OpenStreetMap-Mitwirkende",
                        fontSize = 10.sp,
                        color = Color.Black,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .background(Color.White.copy(alpha = 0.8f))
                            .clickable { uriHandler.openUri("https://www.openstreetmap.org/copyright") }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )

                    // Map Overlay Controls (Zoom +, Zoom -, Current Location)
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = { if (zoom < 18) zoom++ },
                            modifier = Modifier.size(40.dp).testTag("map_zoom_in_btn"),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Vergrößern", tint = MaterialTheme.colorScheme.onSurface)
                        }

                        FilledIconButton(
                            onClick = { if (zoom > 3) zoom-- },
                            modifier = Modifier.size(40.dp).testTag("map_zoom_out_btn"),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Verkleinern", tint = MaterialTheme.colorScheme.onSurface)
                        }

                        if (currentDeviceCoords != null) {
                            FilledIconButton(
                                onClick = {
                                    centerLat = currentDeviceCoords.first
                                    centerLng = currentDeviceCoords.second
                                    pinLat = currentDeviceCoords.first
                                    pinLng = currentDeviceCoords.second
                                    latInputText = String.format(Locale.US, "%.6f", pinLat)
                                    lngInputText = String.format(Locale.US, "%.6f", pinLng)
                                    zoom = 15
                                },
                                modifier = Modifier.size(40.dp).testTag("map_my_location_btn"),
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = "Mein Standort", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    // Bottom Overlay Hint
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 4.dp
                    ) {
                        Text(
                            text = "Tippe auf die Karte, um den Standort für '${location.name}' zu platzieren",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Coordinate Inputs (Editable for fine-tuning)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latInputText,
                        onValueChange = {
                            latInputText = it
                            parseCoordinate(it, 85.0)?.let { lat ->
                                pinLat = lat
                                centerLat = lat
                            }
                        },
                        isError = parseCoordinate(latInputText, 85.0) == null,
                        label = { Text("Breitengrad (Lat)", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("map_lat_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = lngInputText,
                        onValueChange = {
                            lngInputText = it
                            parseCoordinate(it, 180.0)?.let { lng ->
                                pinLng = lng
                                centerLng = lng
                            }
                        },
                        isError = parseCoordinate(lngInputText, 180.0) == null,
                        label = { Text("Längengrad (Lng)", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("map_lng_input"),
                        singleLine = true
                    )
                }

                // Quick City Presets
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Schnellwahl:", style = MaterialTheme.typography.labelSmall)
                    val presets = listOf(
                        "Berlin" to Pair(52.5200, 13.4050),
                        "München" to Pair(48.1351, 11.5820),
                        "Frankfurt" to Pair(50.1109, 8.6821),
                        "Hamburg" to Pair(53.5511, 9.9937)
                    )
                    presets.forEach { (cityName, coords) ->
                        SuggestionChip(
                            onClick = {
                                centerLat = coords.first
                                centerLng = coords.second
                                pinLat = coords.first
                                pinLng = coords.second
                                latInputText = String.format(Locale.US, "%.6f", coords.first)
                                lngInputText = String.format(Locale.US, "%.6f", coords.second)
                                zoom = 14
                            },
                            label = { Text(cityName, fontSize = 11.sp) }
                        )
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).testTag("cancel_map_picker_btn")
                    ) {
                        Text("Abbrechen")
                    }

                    Button(
                        onClick = {
                            onSaveCoordinates(pinLat, pinLng)
                        },
                        enabled = parseCoordinate(latInputText, 85.0) != null && parseCoordinate(lngInputText, 180.0) != null,
                        modifier = Modifier.weight(1.5f).testTag("save_map_coordinates_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Standort übernehmen")
                    }
                }
            }
        }
    }
}

/** Latitude is limited to 85 degrees, the map projection is not defined beyond. */
private fun parseCoordinate(text: String, limit: Double): Double? =
    parseDecimal(text)?.takeIf { it in -limit..limit }

/** Keys ("zoom/x/y") of all tiles needed to fill a map of [size] pixels. */
internal fun visibleTiles(centerLat: Double, centerLng: Double, zoom: Int, size: IntSize): List<String> {
    if (size == IntSize.Zero) return emptyList()
    val tileCount = 1 shl zoom
    val scale = 256.0 * tileCount
    val centerX = (centerLng + 180.0) / 360.0 * scale
    val latRad = Math.toRadians(centerLat)
    val centerY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale

    fun range(center: Double, length: Int) =
        floor((center - length / 2.0) / 256.0).toInt()..floor((center + length / 2.0) / 256.0).toInt()

    return range(centerX, size.width).flatMap { x ->
        range(centerY, size.height).filter { it in 0 until tileCount }.map { y -> "$zoom/${x.mod(tileCount)}/$y" }
    }.distinct()
}

private fun downloadTile(key: String): Bitmap? = try {
    val connection = URL("https://tile.openstreetmap.org/$key.png").openConnection() as HttpURLConnection
    try {
        connection.setRequestProperty("User-Agent", "Zeiterfassung-App/1.0 (Android)")
        connection.connectTimeout = 4000
        connection.readTimeout = 4000
        if (connection.responseCode == 200) connection.inputStream.use(BitmapFactory::decodeStream) else null
    } finally {
        connection.disconnect()
    }
} catch (e: IOException) {
    null // Offline: the placeholder grid stays visible
}
