package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.CommuteDistance
import com.example.data.model.WorkLocation
import com.example.location.AddressSearch
import com.example.location.FoundAddress
import com.example.util.MapCamera
import com.example.util.TileKey
import com.example.util.TimeUtils
import com.example.util.parseDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

// About 24 MB at 256 KB per tile. LruCache is thread-safe.
private val tileMemoryCache = LruCache<TileKey, Bitmap>(96)

// The tile servers are shared, so only a few downloads at once
private val tileDispatcher = Dispatchers.IO.limitedParallelism(2)

private const val PLACE_ZOOM = 16.5

/** Sets the position of [location] by address, by the position of the device or on a map. */
@Composable
fun LocationPickerDialog(
    location: WorkLocation,
    deviceCoordinates: Pair<Double, Double>?,
    homeCoordinates: Pair<Double, Double>?,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onDismiss: () -> Unit,
    onSave: (latitude: Double, longitude: Double) -> Unit
) {
    val context = LocalContext.current
    val addressSearch = remember(context) { AddressSearch(context) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LocationPicker(
            location, deviceCoordinates, homeCoordinates, onLocateDevice, addressSearch::search, onDismiss, onSave,
            Modifier.fillMaxSize().padding(16.dp)
        )
    }
}

@Composable
internal fun LocationPicker(
    location: WorkLocation,
    deviceCoordinates: Pair<Double, Double>?,
    homeCoordinates: Pair<Double, Double>?,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onSearchAddress: suspend (String) -> List<FoundAddress>,
    onDismiss: () -> Unit,
    onSave: (latitude: Double, longitude: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val savedPosition = location.latitude?.let { latitude -> location.longitude?.let { latitude to it } }
    // Null until the user has chosen a position
    var pin by remember { mutableStateOf(savedPosition) }
    var camera by remember {
        val start = savedPosition ?: deviceCoordinates
        mutableStateOf(
            if (start != null) MapCamera(start.first, start.second, PLACE_ZOOM)
            else MapCamera(51.1657, 10.4515, 6.5) // Germany
        )
    }
    var latitudeText by remember { mutableStateOf(savedPosition?.first.toCoordinateText()) }
    var longitudeText by remember { mutableStateOf(savedPosition?.second.toCoordinateText()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<FoundAddress>()) }
    var message by remember { mutableStateOf<String?>(null) }
    // Search or positioning; a new one replaces the one before
    var job by remember { mutableStateOf<Job?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    fun setPin(position: Pair<Double, Double>) {
        // A late result must not move a pin that was set meanwhile
        job?.cancel()
        isBusy = false
        message = null
        results = emptyList()
        pin = position
        latitudeText = position.first.toCoordinateText()
        longitudeText = position.second.toCoordinateText()
    }

    fun showPlace(position: Pair<Double, Double>) {
        setPin(position)
        camera = MapCamera(position.first, position.second, maxOf(camera.zoom, PLACE_ZOOM))
    }

    fun start(action: suspend () -> Unit) {
        job?.cancel()
        focusManager.clearFocus()
        message = null
        results = emptyList()
        isBusy = true
        job = scope.launch {
            action()
            isBusy = false
        }
    }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        start {
            try {
                val found = onSearchAddress(text)
                if (found.size == 1) {
                    showPlace(found.single().latitude to found.single().longitude)
                } else {
                    results = found
                    if (found.isEmpty()) message = "Keine Adresse gefunden"
                }
            } catch (e: IOException) {
                message = "Adresssuche nicht erreichbar"
            }
        }
    }

    fun locate() = start {
        val position = onLocateDevice()
        if (position != null) showPlace(position)
        else message = "Standort konnte nicht ermittelt werden (Ortung prüfen)"
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) locate() else message = "Ohne Berechtigung ist der Standort nicht bekannt"
    }

    fun requestPosition() {
        val permissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val isGranted = permissions.any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (isGranted) locate() else permissionLauncher.launch(permissions)
    }

    // Typed coordinates; both must be valid
    fun onCoordinatesTyped() {
        val latitude = parseCoordinate(latitudeText, MapCamera.MAX_LATITUDE)
        val longitude = parseCoordinate(longitudeText, 180.0)
        pin = if (latitude != null && longitude != null) latitude to longitude else null
        pin?.let { camera = camera.copy(latitude = it.first, longitude = it.second) }
    }

    Surface(
        modifier = modifier.testTag("location_picker"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Standort festlegen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val distance = pin?.takeIf { !location.isHome }?.let { position ->
                        homeCoordinates?.let {
                            TimeUtils.calculateDistanceKm(position.first, position.second, it.first, it.second)
                        }
                    }
                    val details = listOfNotNull(
                        location.name.trim().ifEmpty { null },
                        distance?.let { "${TimeUtils.formatDistance(CommuteDistance(it, isRoad = false))} von Home" }
                    )
                    if (details.isNotEmpty()) {
                        Text(
                            text = details.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Adresse oder Ort suchen") },
                singleLine = true,
                trailingIcon = {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = ::search, modifier = Modifier.testTag("search_address")) {
                            Icon(Icons.Default.Search, contentDescription = "Suchen")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.fillMaxWidth().testTag("address_input")
            )
            message?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("picker_message")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                LocationMap(camera, { change -> camera = change(camera) }, pin, onTap = ::setPin, Modifier.fillMaxSize())

                Column(
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapButton(Icons.Default.MyLocation, "Mein Standort", ::requestPosition, "map_my_location")
                    MapButton(Icons.Default.Add, "Vergrößern", { camera = camera.zoomedBy(2.0) }, "map_zoom_in")
                    MapButton(Icons.Default.Remove, "Verkleinern", { camera = camera.zoomedBy(0.5) }, "map_zoom_out")
                }

                if (pin == null) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 4.dp
                    ) {
                        Text(
                            text = "Zum Festlegen auf die Karte tippen",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (results.isNotEmpty()) {
                    Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 6.dp, shadowElevation = 6.dp) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            results.forEachIndexed { index, address ->
                                if (index > 0) HorizontalDivider()
                                Text(
                                    text = address.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showPlace(address.latitude to address.longitude) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("address_result_$index")
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoordinateField("Breitengrad", latitudeText, MapCamera.MAX_LATITUDE, "map_lat_input", Modifier.weight(1f)) {
                    latitudeText = it
                    onCoordinatesTyped()
                }
                CoordinateField("Längengrad", longitudeText, 180.0, "map_lng_input", Modifier.weight(1f)) {
                    longitudeText = it
                    onCoordinatesTyped()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                Button(
                    onClick = { pin?.let { onSave(it.first, it.second) } },
                    enabled = pin != null,
                    modifier = Modifier.testTag("save_position")
                ) { Text("Übernehmen") }
            }
        }
    }
}

/**
 * Map that is moved with one finger and zoomed with two fingers or a double tap.
 *
 * @param onCameraChange gets the change instead of the new camera, because several moves can arrive per frame
 */
@Composable
private fun LocationMap(
    camera: MapCamera,
    onCameraChange: (change: (MapCamera) -> MapCamera) -> Unit,
    pin: Pair<Double, Double>?,
    onTap: (Pair<Double, Double>) -> Unit,
    modifier: Modifier = Modifier
) {
    // The gestures keep running when the camera changes
    val currentCamera by rememberUpdatedState(camera)
    val currentOnCameraChange by rememberUpdatedState(onCameraChange)
    val currentOnTap by rememberUpdatedState(onTap)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var loadedTiles by remember { mutableIntStateOf(0) }

    val neededTiles = remember(camera, size) { camera.visibleTiles(size.width, size.height).map { it.key }.distinct() }
    LaunchedEffect(neededTiles) {
        neededTiles.filter { tileMemoryCache.get(it) == null }.forEach { key ->
            launch {
                withContext(tileDispatcher) { downloadTile(key)?.let { tileMemoryCache.put(key, it) } }
                loadedTiles++
            }
        }
    }

    Box(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("location_map")
                .onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        currentOnCameraChange {
                            it.movedBy(pan.x.toDouble(), pan.y.toDouble())
                                .zoomedBy(zoom.toDouble(), centroid.x - size.width / 2.0, centroid.y - size.height / 2.0)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            currentOnCameraChange {
                                it.zoomedBy(2.0, tap.x - size.width / 2.0, tap.y - size.height / 2.0)
                            }
                        },
                        onTap = { currentOnTap(currentCamera.positionAt(it.x - size.width / 2.0, it.y - size.height / 2.0)) }
                    )
                }
        ) {
            loadedTiles // Redraws when a tile was loaded
            drawRect(Color(0xFFE5E7EB))
            camera.visibleTiles(size.width, size.height).forEach { tile ->
                // Rounded edges, so that there are no gaps between tiles
                val left = tile.left.roundToInt()
                val top = tile.top.roundToInt()
                val area = IntSize((tile.left + tile.size).roundToInt() - left, (tile.top + tile.size).roundToInt() - top)
                drawTile(tile.key, IntOffset(left, top), area)
            }
            pin?.let { (latitude, longitude) ->
                val (x, y) = camera.offsetOf(latitude, longitude)
                drawPin(Offset((size.width / 2.0 + x).toFloat(), (size.height / 2.0 + y).toFloat()))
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
    }
}

/** Draws the tile, or the matching part of a coarser one until it is loaded. */
private fun DrawScope.drawTile(key: TileKey, offset: IntOffset, area: IntSize) {
    for (levels in 0..minOf(4, key.zoom)) {
        val bitmap = tileMemoryCache.get(TileKey(key.zoom - levels, key.x shr levels, key.y shr levels)) ?: continue
        val part = bitmap.width shr levels
        val mask = (1 shl levels) - 1
        drawImage(
            image = bitmap.asImageBitmap(),
            srcOffset = IntOffset((key.x and mask) * part, (key.y and mask) * part),
            srcSize = IntSize(part, part),
            dstOffset = offset,
            dstSize = area
        )
        return
    }
    drawRect(
        color = Color(0xFFF3F4F6),
        topLeft = Offset(offset.x + 1f, offset.y + 1f),
        size = Size(area.width - 1f, area.height - 1f)
    )
}

private fun DrawScope.drawPin(tip: Offset) {
    val center = tip - Offset(0f, 20.dp.toPx())
    drawLine(Color(0xFF7F1D1D), center, tip, strokeWidth = 3.dp.toPx())
    drawCircle(Color(0xFFDC2626), radius = 11.dp.toPx(), center = center)
    drawCircle(Color.White, radius = 4.dp.toPx(), center = center)
    drawCircle(Color.White, radius = 11.dp.toPx(), center = center, style = Stroke(1.5.dp.toPx()))
}

@Composable
private fun MapButton(icon: ImageVector, description: String, onClick: () -> Unit, testTag: String) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) { Icon(icon, contentDescription = description) }
}

@Composable
private fun CoordinateField(
    label: String,
    text: String,
    limit: Double,
    testTag: String,
    modifier: Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        isError = text.isNotBlank() && parseCoordinate(text, limit) == null,
        label = { Text(label) },
        modifier = modifier.testTag(testTag),
        singleLine = true
    )
}

private fun Double?.toCoordinateText(): String = if (this == null) "" else String.format(Locale.US, "%.6f", this)

private fun parseCoordinate(text: String, limit: Double): Double? =
    parseDecimal(text)?.takeIf { it in -limit..limit }

private fun downloadTile(key: TileKey): Bitmap? = try {
    val connection = URL("https://tile.openstreetmap.org/${key.zoom}/${key.x}/${key.y}.png").openConnection() as HttpURLConnection
    try {
        connection.setRequestProperty("User-Agent", "Zeiterfassung-App/1.0 (Android)")
        connection.connectTimeout = 4000
        connection.readTimeout = 4000
        if (connection.responseCode == 200) connection.inputStream.use(BitmapFactory::decodeStream) else null
    } finally {
        connection.disconnect()
    }
} catch (e: IOException) {
    null // Offline: the placeholder stays visible
}
