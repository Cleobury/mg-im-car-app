package dev.mgwidget.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun MapScreen(vm: CarViewModel) {
    val s = vm.snapshot
    val ctx = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var recenterCar by remember { mutableIntStateOf(0) }
    var recenterPhone by remember { mutableIntStateOf(0) }
    var hasLocation by remember { mutableStateOf(locationGranted(ctx)) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        hasLocation = r.values.any { it }
        if (hasLocation) recenterPhone++
    }
    val car = if (s.hasLocation) LatLon(s.latitude!!, s.longitude!!) else null

    ScreenColumn {
        vm.error?.let { ErrorBanner(it) }

        SectionCard("Location", trailing = { RefreshButton(vm) { vm.refresh(live = false) } }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .clip(RoundedCornerShape(20.dp)),
            ) {
                CarMap(
                    CarMapState(
                        car = car,
                        carLabel = vm.vehicleName,
                        showPhone = hasLocation,
                        dark = dark,
                        recenterCarKey = recenterCar,
                        recenterPhoneKey = recenterPhone,
                    ),
                    Modifier.matchParentSize(),
                )
                Row(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIconButton(
                        onClick = {
                            if (hasLocation) recenterPhone++
                            else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f), androidx.compose.foundation.shape.CircleShape),
                    ) { Icon(Icons.Filled.MyLocation, "My location") }
                    AppIconButton(
                        onClick = { recenterCar++ },
                        modifier = Modifier.size(44.dp), fill = BlueFill,
                    ) { Icon(Icons.Filled.DirectionsCar, "Recenter on the car") }
                }
                Text(
                    "© OpenStreetMap contributors",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                )
            }

            if (car == null) {
                Hint("No location yet. Refresh here, or use Wake car on Home for a live position.")
            } else {
                val coords = "%.6f, %.6f".format(car.lat, car.lon)
                InfoRow("Last updated", timeText(s.gpsTimeMillis ?: s.statusTimeMillis))
                InfoRow("GPS fix", gpsText(s.gpsStatus))
                InfoRow("Coordinates", coords)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(
                        onClick = { openInMaps(ctx, car, vm.vehicleName) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Map, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Google Maps")
                    }
                    AppButton(onClick = { directions(ctx, car) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Directions, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Directions")
                    }
                }
                AppButton(onClick = { copy(ctx, "Car location", coords) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy coordinates")
                }
            }
            if (!hasLocation) Hint("Tap the location button to show your phone on the map too (asks for permission).")
        }

        FindMyCarCard(vm)
    }
}

private fun locationGranted(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun gpsText(code: Int?) = when (code) {
    null -> "—"
    0 -> "No signal"
    1 -> "Time only"
    2 -> "2D"
    3 -> "3D"
    else -> "Code $code"
}

/** Opens Google Maps (or any maps app) at the car. No API key needed. */
private fun openInMaps(ctx: Context, car: LatLon, label: String) {
    val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:${car.lat},${car.lon}?q=${car.lat},${car.lon}(${Uri.encode(label)})"))
        .setPackage("com.google.android.apps.maps")
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=${car.lat},${car.lon}"))
    runCatching { ctx.startActivity(geo) }.recoverCatching { ctx.startActivity(web) }
        .onFailure { Toast.makeText(ctx, "No maps app found", Toast.LENGTH_SHORT).show() }
}

/** Walking directions to the car in Google Maps (web link as a fallback). */
private fun directions(ctx: Context, car: LatLon) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${car.lat},${car.lon}&mode=w"))
        .setPackage("com.google.android.apps.maps")
    val web = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${car.lat},${car.lon}&travelmode=walking"),
    )
    runCatching { ctx.startActivity(nav) }.recoverCatching { ctx.startActivity(web) }
        .onFailure { Toast.makeText(ctx, "No maps app found", Toast.LENGTH_SHORT).show() }
}
