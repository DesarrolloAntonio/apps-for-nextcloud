package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.CLOSE_ZOOM
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapCamera
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cameraFor
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.tripbook.R
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** A line on the map: part of a route, or the way between two stops when the road is not known. */
data class MapLine(val points: List<GeoPoint>, val color: Color, val dashed: Boolean = false)

/** Where the map is. It outlives the map, so a rotation does not move it. */
@Stable
class TripbookMapState internal constructor(initial: MapCamera? = null) {

    var camera by mutableStateOf(initial)
        internal set

    internal var move by mutableStateOf<MapMove?>(null)

    /** What it was put to show, until a finger moves it. */
    internal var shown: MapMove.Fit? = null

    /** Shows all of [points], leaving [padding] around them. It waits for the map to have a size. */
    fun fit(
        points: List<GeoPoint>,
        padding: MapPadding = MapPadding(DEFAULT_PADDING),
        maxZoom: Double = CLOSE_ZOOM,
        animate: Boolean = false
    ) {
        if (points.isNotEmpty()) move = MapMove.Fit(points, padding, maxZoom, animate).also { shown = it }
    }

    /**
     * The same as before with another [padding]: what the bars cover is not known until they are on screen, and what is
     * under them can be neither seen nor touched.
     */
    fun keepShown(padding: MapPadding) {
        val last = shown?.takeIf { it.padding != padding } ?: return
        fit(last.points, padding, last.maxZoom)
    }

    fun moveTo(camera: MapCamera, animate: Boolean = true) {
        shown = null
        move = MapMove.To(camera, animate)
    }

    private companion object {
        const val DEFAULT_PADDING = 48.0
    }
}

internal sealed interface MapMove {
    val animate: Boolean

    data class Fit(
        val points: List<GeoPoint>,
        val padding: MapPadding,
        val maxZoom: Double,
        override val animate: Boolean
    ) : MapMove

    data class To(val camera: MapCamera, override val animate: Boolean) : MapMove
}

@Composable
fun rememberTripbookMapState(vararg keys: Any?): TripbookMapState = rememberSaveable(
    inputs = keys,
    saver = Saver(
        save = { state -> state.camera?.let { listOf(it.center.latitude, it.center.longitude, it.zoom) } },
        restore = { (latitude, longitude, zoom) ->
            TripbookMapState(MapCamera(GeoPoint(latitude, longitude), zoom))
        }
    )
) { TripbookMapState() }

/** Puts views of the app on places of the map. */
@Stable
class TripbookMapScope internal constructor(box: BoxScope, private val state: TripbookMapState) : BoxScope by box {

    /** Leaves the view with its [anchor] on [point], and moves it with the map. */
    fun Modifier.at(point: GeoPoint, anchor: Alignment = Alignment.Center): Modifier =
        align(Alignment.Center).layout { measurable, _ ->
            val view = measurable.measure(Constraints())
            layout(0, 0) {
                // Read here and not in the composition: a map that moves only places its views again.
                val offset = state.camera?.offsetOf(point) ?: return@layout
                val corner = anchor.align(IntSize(view.width, view.height), IntSize.Zero, layoutDirection)
                view.place((offset.x * density).toInt() + corner.x, (offset.y * density).toInt() + corner.y)
            }
        }
}

/**
 * A map of OpenFreeMap that always looks north, with [content] on top of it.
 *
 * It neither turns nor tilts, so where each thing falls is worked out here and what is on the map are views of the app,
 * with their own touch and their own words for TalkBack.
 */
@Composable
fun TripbookMap(
    state: TripbookMapState,
    modifier: Modifier = Modifier,
    lines: List<MapLine> = emptyList(),
    isInteractive: Boolean = true,
    onClick: ((GeoPoint) -> Unit)? = null,
    /** What touching a still map does, for TalkBack. */
    clickLabel: String? = null,
    content: @Composable TripbookMapScope.() -> Unit = {},
) {
    val density = LocalDensity.current
    var size by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .onSizeChanged {
                size = with(density) { it.width.toDp().value.toDouble() to it.height.toDp().value.toDouble() }
            }
    ) {
        if (!LocalInspectionMode.current) {
            MapSurface(
                state = state,
                lines = lines,
                isInteractive = isInteractive,
                onClick = onClick,
                onReady = { map = it },
                modifier = Modifier.fillMaxSize()
            )
        }
        // A still map leaves the touches to what it is in: the map itself would keep them, and the list would not scroll.
        if (!isInteractive) {
            Box(
                Modifier.matchParentSize().then(
                    if (onClick == null) Modifier.pointerInput(Unit) { } else Modifier.clickable(
                        onClickLabel = clickLabel, role = Role.Button
                    ) { state.camera?.let { onClick(it.center) } }
                )
            )
        }
        // Clipped, or a pin outside the map would be drawn over what is beside it.
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(0.dp))) {
            TripbookMapScope(this, state).content()
        }
    }

    val move = state.move
    LaunchedEffect(map, size, move) {
        val ready = map ?: return@LaunchedEffect
        val (width, height) = size?.takeIf { it.first > 0 && it.second > 0 } ?: return@LaunchedEffect
        val camera = when (move) {
            is MapMove.Fit -> cameraFor(move.points, width, height, move.padding, move.maxZoom)
            is MapMove.To -> move.camera
            null -> null
        } ?: return@LaunchedEffect
        val update = CameraUpdateFactory.newCameraPosition(camera.toPosition())
        if (move?.animate == true) {
            ready.animateCamera(update)
        } else {
            ready.moveCamera(update)
            // Asked to the map and not taken from what was asked for: it does not go past the edge of the world.
            state.camera = ready.cameraPosition.toCamera() ?: camera
        }
        // Another one may have been asked for while this one waited for the map.
        if (state.move === move) state.move = null
    }
}

@Composable
private fun MapSurface(
    state: TripbookMapState,
    lines: List<MapLine>,
    isInteractive: Boolean,
    onClick: ((GeoPoint) -> Unit)?,
    onReady: (MapLibreMap) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnClick by rememberUpdatedState(onClick)
    val mapView = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            // In a view of its own window it would not move together with the pins, nor have round corners.
            .textureMode(true)
            .logoEnabled(false)
            .attributionEnabled(false)
            .compassEnabled(false)
        state.camera?.let { options.camera(it.toPosition()) }
        MapView(context, options)
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(mapView, lifecycle) {
        val follower = MapLifecycle(mapView)
        lifecycle.addObserver(follower)
        onDispose {
            lifecycle.removeObserver(follower)
            follower.destroy()
        }
    }
    DisposableEffect(mapView) {
        var isDisposed = false
        mapView.getMapAsync { ready ->
            if (isDisposed) return@getMapAsync
            ready.uiSettings.setRotateGesturesEnabled(false)
            ready.uiSettings.setTiltGesturesEnabled(false)
            ready.addOnCameraMoveListener { ready.cameraPosition.toCamera()?.let { state.camera = it } }
            ready.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) state.shown = null
            }
            ready.addOnMapClickListener { point ->
                currentOnClick?.invoke(GeoPoint(point.latitude, point.longitude))
                currentOnClick != null
            }
            map = ready
            onReady(ready)
        }
        onDispose { isDisposed = true }
    }

    // The theme of the app and not the one of the system: the user can choose another in the settings.
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    LaunchedEffect(map, isDark) {
        style = null
        map?.setStyle(Style.Builder().fromUri(if (isDark) DARK_STYLE else LIGHT_STYLE)) { style = it }
    }
    LaunchedEffect(map, isInteractive) {
        map?.uiSettings?.run {
            setScrollGesturesEnabled(isInteractive)
            setZoomGesturesEnabled(isInteractive)
            setDoubleTapGesturesEnabled(isInteractive)
            setQuickZoomGesturesEnabled(isInteractive)
        }
    }
    val casing = MaterialTheme.colorScheme.surface
    LaunchedEffect(style, lines, casing) { style?.takeIf { it.isFullyLoaded }?.draw(lines, casing) }

    AndroidView(factory = { mapView }, modifier = modifier)
}

/** The credit the data of the map asks for, which leads to its licence. */
@Composable
fun MapCredit(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.tripbook_map_credit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
            .clickable { context.openOutside(LICENCE.toUri()) }
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Takes the map through the life of the screen, and never twice through the same step. */
private class MapLifecycle(private val view: MapView) : LifecycleEventObserver {
    private var isCreated = false
    private var isStarted = false
    private var isResumed = false

    override fun onStateChanged(source: androidx.lifecycle.LifecycleOwner, event: Lifecycle.Event) = when (event) {
        Lifecycle.Event.ON_CREATE -> create()
        Lifecycle.Event.ON_START -> start()
        Lifecycle.Event.ON_RESUME -> resume()
        Lifecycle.Event.ON_PAUSE -> pause()
        Lifecycle.Event.ON_STOP -> stop()
        Lifecycle.Event.ON_DESTROY -> destroy()
        Lifecycle.Event.ON_ANY -> Unit
    }

    private fun create() {
        if (isCreated) return
        isCreated = true
        view.onCreate(null)
    }

    private fun start() {
        if (isStarted || !isCreated) return
        isStarted = true
        view.onStart()
    }

    private fun resume() {
        if (isResumed || !isStarted) return
        isResumed = true
        view.onResume()
    }

    private fun pause() {
        if (!isResumed) return
        isResumed = false
        view.onPause()
    }

    private fun stop() {
        pause()
        if (!isStarted) return
        isStarted = false
        view.onStop()
    }

    fun destroy() {
        stop()
        if (!isCreated) return
        isCreated = false
        view.onDestroy()
    }
}

private fun MapCamera.toPosition(): CameraPosition = CameraPosition.Builder()
    .target(LatLng(center.latitude, center.longitude)).zoom(zoom).tilt(0.0).bearing(0.0).build()

private fun CameraPosition.toCamera(): MapCamera? =
    target?.let { MapCamera(GeoPoint(it.latitude, it.longitude), zoom) }

private fun Style.draw(lines: List<MapLine>, casing: Color) {
    val features = FeatureCollection.fromFeatures(
        lines.filter { it.points.size > 1 }.map { line ->
            val points = line.points.map { Point.fromLngLat(it.longitude, it.latitude) }
            Feature.fromGeometry(LineString.fromLngLats(points)).apply {
                addStringProperty(COLOR, line.color.toHex())
                addBooleanProperty(DASHED, line.dashed)
            }
        }
    )
    val source = getSourceAs<GeoJsonSource>(LINES)
    if (source != null) {
        source.setGeoJson(features)
        (getLayer("$LINES-casing") as? LineLayer)?.setProperties(PropertyFactory.lineColor(casing.toArgb()))
        return
    }
    if (lines.isEmpty()) return
    addSource(GeoJsonSource(LINES, features))
    fun layer(name: String, dashed: Boolean, vararg look: org.maplibre.android.style.layers.PropertyValue<*>) =
        LineLayer("$LINES-$name", LINES)
            .withFilter(Expression.eq(Expression.get(DASHED), Expression.literal(dashed)))
            .withProperties(
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND), *look
            )
    val color = PropertyFactory.lineColor(Expression.toColor(Expression.get(COLOR)))
    addLayer(layer("casing", false, PropertyFactory.lineColor(casing.toArgb()), PropertyFactory.lineWidth(8f)))
    addLayer(layer("solid", false, color, PropertyFactory.lineWidth(4.5f)))
    addLayer(layer("dashed", true, color, PropertyFactory.lineWidth(3.5f), PropertyFactory.lineDasharray(arrayOf(0.2f, 2.2f))))
}

private fun Color.toHex(): String = "#%06X".format(java.util.Locale.ROOT, toArgb() and 0xFFFFFF)

private const val LINES = "tripbook-lines"
private const val COLOR = "color"
private const val DASHED = "dashed"
private const val LICENCE = "https://www.openstreetmap.org/copyright"
