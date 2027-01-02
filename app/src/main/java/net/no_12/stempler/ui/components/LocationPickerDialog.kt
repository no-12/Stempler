package net.no_12.stempler.ui.components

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
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.no_12.stempler.R
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.Coordinates
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.location.AddressSearch
import net.no_12.stempler.location.FoundAddress
import net.no_12.stempler.location.MapCamera
import net.no_12.stempler.location.MapTiles
import net.no_12.stempler.location.TileKey
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.text
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.util.parseDecimal

private const val PLACE_ZOOM = 16.5

/** @param onSave gets the address only if one was chosen from the search */
@Composable
fun LocationPickerDialog(
    location: WorkLocation,
    deviceCoordinates: Coordinates?,
    homeCoordinates: Coordinates?,
    onLocateDevice: suspend () -> Coordinates?,
    onDismiss: () -> Unit,
    onSave: (Coordinates, foundAddress: String?) -> Unit
) {
    val context = LocalContext.current
    val addressSearch = remember(context) { AddressSearch(context) }
    var isPinChanged by rememberSaveable { mutableStateOf(false) }
    FullSizeDialog(onDismiss, hasChanges = isPinChanged) {
        LocationPicker(
            location, deviceCoordinates, homeCoordinates, onLocateDevice, addressSearch::search, onDismiss, onSave,
            onPinChange = { isPinChanged = it }
        )
    }
}

@Composable
internal fun LocationPicker(
    location: WorkLocation,
    deviceCoordinates: Coordinates?,
    homeCoordinates: Coordinates?,
    onLocateDevice: suspend () -> Coordinates?,
    onSearchAddress: suspend (String) -> List<FoundAddress>,
    onDismiss: () -> Unit,
    onSave: (Coordinates, foundAddress: String?) -> Unit,
    onPinChange: (isChanged: Boolean) -> Unit = {}
) {
    val savedPosition = location.coordinates
    var pin by rememberSaveable { mutableStateOf(savedPosition) }
    var camera by rememberSaveable {
        val start = savedPosition ?: deviceCoordinates
        mutableStateOf(
            if (start != null) MapCamera(start.latitude, start.longitude, PLACE_ZOOM)
            else MapCamera(51.1657, 10.4515, 6.5) // Germany
        )
    }
    var latitudeText by rememberSaveable { mutableStateOf(savedPosition?.latitude.toCoordinateText()) }
    var longitudeText by rememberSaveable { mutableStateOf(savedPosition?.longitude.toCoordinateText()) }
    var query by rememberSaveable { mutableStateOf(location.address) }
    var foundAddress by rememberSaveable { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf(emptyList<FoundAddress>()) }
    var message by remember { mutableStateOf<UiText?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(pin, foundAddress) { onPinChange(pin != savedPosition || foundAddress != null) }

    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    /** A late result must not move a pin that was set meanwhile. */
    fun cancelJob() {
        job?.cancel()
        isBusy = false
    }

    fun setPin(position: Coordinates) {
        cancelJob()
        message = null
        results = emptyList()
        pin = position
        latitudeText = position.latitude.toCoordinateText()
        longitudeText = position.longitude.toCoordinateText()
    }

    fun showPlace(position: Coordinates) {
        setPin(position)
        camera = MapCamera(position.latitude, position.longitude, maxOf(camera.zoom, PLACE_ZOOM))
    }

    fun showAddress(address: FoundAddress) {
        showPlace(address.position)
        foundAddress = address.label
    }

    fun start(action: suspend () -> Unit) {
        cancelJob()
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
                    showAddress(found.single())
                } else {
                    results = found
                    if (found.isEmpty()) message = textOf(R.string.address_not_found)
                }
            } catch (e: IOException) {
                message = textOf(R.string.address_search_failed)
            }
        }
    }

    fun locate() = start {
        val position = onLocateDevice()
        if (position != null) showPlace(position)
        else message = textOf(R.string.position_failed)
    }

    val requestPosition = rememberWithLocationPermission(
        onGranted = ::locate,
        onDenied = { message = textOf(R.string.position_no_permission) }
    )

    fun onCoordinatesTyped() {
        cancelJob()
        val latitude = parseCoordinate(latitudeText, MapCamera.MAX_LATITUDE)
        val longitude = parseCoordinate(longitudeText, 180.0)
        pin = if (latitude != null && longitude != null) Coordinates(latitude, longitude) else null
        pin?.let { camera = camera.copy(latitude = it.latitude, longitude = it.longitude) }
    }

    FullSizeDialogContent(
        title = stringResource(R.string.position_set),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.apply),
        onConfirm = { pin?.let { onSave(it, foundAddress) } },
        confirmEnabled = pin != null,
        confirmTestTag = "save_position",
        dismissTestTag = "cancel_position",
        modifier = Modifier.testTag("location_picker")
    ) {
        val distance = pin?.takeIf { !location.isHome }?.let { position -> homeCoordinates?.let(position::distanceKmTo) }
        val details = listOfNotNull(
            location.name.trim().ifEmpty { null },
            distance?.let { stringResource(R.string.distance_from_home, CommuteDistance(it, isRoad = false).text.asString()) }
        )
        if (details.isNotEmpty()) {
            HintText(details.joinToString(" • "))
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.address_hint)) },
            singleLine = true,
            trailingIcon = {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = ::search, modifier = Modifier.testTag("search_address")) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth().testTag("address_input")
        )
        message?.let {
            ErrorText(it.asString(), modifier = Modifier.testTag("picker_message"))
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
                MapButton(Icons.Default.MyLocation, stringResource(R.string.map_my_position), requestPosition, "map_my_location")
                MapButton(Icons.Default.Add, stringResource(R.string.map_zoom_in), { camera = camera.zoomedBy(2.0) }, "map_zoom_in")
                MapButton(Icons.Default.Remove, stringResource(R.string.map_zoom_out), { camera = camera.zoomedBy(0.5) }, "map_zoom_out")
            }

            if (pin == null) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 4.dp
                ) {
                    Text(
                        text = stringResource(R.string.map_hint),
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
                                    .clickable { showAddress(address) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("address_result_$index")
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoordinateField(stringResource(R.string.latitude), latitudeText, MapCamera.MAX_LATITUDE, "map_lat_input", Modifier.weight(1f)) {
                latitudeText = it
                onCoordinatesTyped()
            }
            CoordinateField(stringResource(R.string.longitude), longitudeText, 180.0, "map_lng_input", Modifier.weight(1f)) {
                longitudeText = it
                onCoordinatesTyped()
            }
        }
    }
}

/** @param onCameraChange gets the change instead of the new camera, because several moves can arrive per frame */
@Composable
private fun LocationMap(
    camera: MapCamera,
    onCameraChange: (change: (MapCamera) -> MapCamera) -> Unit,
    pin: Coordinates?,
    onTap: (Coordinates) -> Unit,
    modifier: Modifier = Modifier
) {
    // The gestures outlive a change of the camera
    val currentCamera by rememberUpdatedState(camera)
    val currentOnCameraChange by rememberUpdatedState(onCameraChange)
    val currentOnTap by rememberUpdatedState(onTap)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val context = LocalContext.current
    var loadedTiles by remember { mutableIntStateOf(0) }

    val neededTiles = remember(camera, size) { camera.visibleTiles(size.width, size.height).map { it.key }.distinct() }
    LaunchedEffect(neededTiles) {
        neededTiles.filter { MapTiles[it] == null }.forEach { key ->
            launch {
                MapTiles.load(context, key)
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
            loadedTiles // redraws when a tile was loaded
            drawRect(Color(0xFFE5E7EB))
            camera.visibleTiles(size.width, size.height).forEach { tile ->
                // Rounded, so that there are no gaps between tiles
                val left = tile.left.roundToInt()
                val top = tile.top.roundToInt()
                val area = IntSize((tile.left + tile.size).roundToInt() - left, (tile.top + tile.size).roundToInt() - top)
                drawTile(tile.key, IntOffset(left, top), area)
            }
            pin?.let {
                val (x, y) = camera.offsetOf(it)
                drawPin(Offset((size.width / 2.0 + x).toFloat(), (size.height / 2.0 + y).toFloat()))
            }
        }

        // Required by the OpenStreetMap licence
        val uriHandler = LocalUriHandler.current
        Text(
            text = stringResource(R.string.map_attribution),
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

private fun DrawScope.drawTile(key: TileKey, offset: IntOffset, area: IntSize) {
    for (levels in 0..minOf(4, key.zoom)) {
        val bitmap = MapTiles[TileKey(key.zoom - levels, key.x shr levels, key.y shr levels)] ?: continue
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
