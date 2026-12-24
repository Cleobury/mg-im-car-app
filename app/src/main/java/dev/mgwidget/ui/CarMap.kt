package dev.mgwidget.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** A position in decimal degrees. The car reports micro-degrees (51501000 = 51.501). */
data class LatLon(val lat: Double, val lon: Double)

/** What the map screen asks of a map, so another implementation (e.g. Google Maps with a key) can be swapped in. */
data class CarMapState(
    val car: LatLon?,
    val carLabel: String,
    /** Show the phone's own location (only when location permission is granted). */
    val showPhone: Boolean,
    val dark: Boolean,
    /** Bump to move the camera back to the car. */
    val recenterCarKey: Int,
    /** Bump to move the camera to the phone. */
    val recenterPhoneKey: Int,
)

/** The map used by the app. OpenStreetMap through osmdroid: no API key or billing needed. */
@Composable
fun CarMap(state: CarMapState, modifier: Modifier = Modifier) = OsmCarMap(state, modifier)

/**
 * osmdroid implementation. Tiles come from OpenStreetMap's standard tile server, so the OSM tile usage
 * policy applies: a real user agent (the app's package name) and the cache osmdroid keeps on its own.
 */
@Composable
private fun OsmCarMap(state: CarMapState, modifier: Modifier) {
    val ctx = LocalContext.current
    val steel = CarColors.PaintMid.toArgb()
    val map = remember { createMapView(ctx) }
    val carMarker = remember {
        Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = dot(ctx, steel, sizeDp = 22)
            setInfoWindow(null)
        }
    }
    val phoneOverlay = remember { MyLocationNewOverlay(GpsMyLocationProvider(ctx), map) }

    DisposableEffect(map) {
        map.onResume()
        onDispose {
            phoneOverlay.disableMyLocation()
            map.onPause()
            map.onDetach()
        }
    }

    LaunchedEffect(state.dark) {
        map.overlayManager.tilesOverlay.setColorFilter(if (state.dark) TilesOverlay.INVERT_COLORS else null)
        map.invalidate()
    }

    LaunchedEffect(state.car, state.carLabel) {
        val car = state.car
        if (car == null) {
            map.overlays.remove(carMarker)
        } else {
            carMarker.position = GeoPoint(car.lat, car.lon)
            carMarker.title = state.carLabel
            if (carMarker !in map.overlays) map.overlays.add(carMarker)
        }
        map.invalidate()
    }

    LaunchedEffect(state.showPhone) {
        if (state.showPhone) {
            phoneOverlay.enableMyLocation()
            if (phoneOverlay !in map.overlays) map.overlays.add(phoneOverlay)
        } else {
            phoneOverlay.disableMyLocation()
            map.overlays.remove(phoneOverlay)
        }
        map.invalidate()
    }

    LaunchedEffect(state.recenterCarKey, state.car) {
        state.car?.let {
            map.controller.setZoom(16.0)
            map.controller.animateTo(GeoPoint(it.lat, it.lon))
        }
    }

    LaunchedEffect(state.recenterPhoneKey) {
        if (state.recenterPhoneKey > 0) phoneOverlay.myLocation?.let { map.controller.animateTo(it) }
    }

    AndroidView(factory = { map }, modifier = modifier)
}

private fun createMapView(ctx: Context): MapView {
    Configuration.getInstance().apply {
        load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        userAgentValue = ctx.packageName
        osmdroidBasePath = ctx.cacheDir.resolve("osmdroid")
        osmdroidTileCache = ctx.cacheDir.resolve("osmdroid/tiles")
    }
    return MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        isTilesScaledToDpi = true
        controller.setZoom(5.0)
        controller.setCenter(GeoPoint(54.0, -2.5)) // UK until the car's position is known
    }
}

/** A round marker with a white rim. */
private fun dot(ctx: Context, color: Int, sizeDp: Int): GradientDrawable {
    val px = (sizeDp * ctx.resources.displayMetrics.density).toInt()
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((3 * ctx.resources.displayMetrics.density).toInt(), android.graphics.Color.WHITE)
        setSize(px, px)
    }
}
