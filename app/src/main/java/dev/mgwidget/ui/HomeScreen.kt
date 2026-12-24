package dev.mgwidget.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AirlineSeatReclineNormal
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mgwidget.CarSnapshot
import dev.mgwidget.CommandCatalog
import dev.mgwidget.CommandInfo
import dev.mgwidget.Efficiency
import dev.mgwidget.Units
import dev.mgwidget.openClosed

/** The small control tiles on Home. To change which ones show, and their order, edit [HOME_TILES]. */
private enum class HomeTile { DEFROST, DRIVER_SEAT, FIND, DIGITAL_KEY, WAKE_CAR }

private val HOME_TILES = listOf(HomeTile.DEFROST, HomeTile.DRIVER_SEAT, HomeTile.FIND)

/** At a glance, plus the most used controls. Sized to need no scrolling on a normal phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: CarViewModel, onEfficiency: () -> Unit, onSettings: () -> Unit, onDetails: () -> Unit) {
    val s = vm.snapshot
    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = { vm.refresh(live = false) },
        modifier = Modifier.fillMaxSize(),
    ) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Column(Modifier.fillMaxWidth().waves(tall = true).statusBarsPadding().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 39.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(vm.vehicleName, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Car reported ${timeText(s.statusTimeMillis)}", style = MaterialTheme.typography.bodySmall, color = HeaderMuted)
                        }
                        NumberPlate(vm)
                        Spacer(Modifier.width(10.dp))
                        IconButton(
                            onClick = onSettings,
                            modifier = Modifier.background(Color.White.copy(alpha = 0.16f), CircleShape).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                        ) { Icon(Icons.Outlined.Settings, "Settings") }
                    }
                    Box(Modifier.padding(top = 12.dp)) { CarWithHotspots(vm) }
                    BatteryHero(s, vm.useMiles)
                }
            }
            Column(
                // Up into the space the header's lower wave leaves.
                Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 2.dp + LocalBottomSpace.current),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
            vm.error?.let { ErrorBanner(it) }
            LockBar(vm)
            ClimateTile(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HOME_TILES.forEach { ControlTile(it, vm, Modifier.weight(1f)) }
            }
            CommandCatalog.run { CommandFailure(vm, climateStart, climateStop, defrostFront, seatRight, findCar, findCarLights, findCarStop) }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val rate = remember(vm.history, vm.batteryKwh) {
                    Efficiency.lastDays(vm.history, 30, System.currentTimeMillis()).kmPerKwh(vm.batteryKwh)
                }
                GlanceCard(
                    rate?.let { Units.efficiency(it, vm.useMiles) } ?: "Not enough yet", "Efficiency, 30 days",
                    if (rate != null) MaterialTheme.colorScheme.ok else Color.Unspecified, "Efficiency details", Modifier.weight(1f), onEfficiency,
                )
                val open = s.openParts()
                val reported = s.closures().values.any { it != null }
                GlanceCard(
                    when { !reported -> "Not reported"; open.isEmpty() -> "All closed"; open.size == 1 -> "${open[0]} open"; else -> "${open.size} open" },
                    "Doors, tyres and more",
                    when { !reported -> Color.Unspecified; open.isEmpty() -> MaterialTheme.colorScheme.ok; else -> MaterialTheme.colorScheme.tertiary },
                    "Car details", Modifier.weight(1f), onDetails,
                )
            }
            }
        }
        StatusBarShade((scroll.value / 300f).coerceAtMost(1f))
    }
}

@Composable
private fun GlanceCard(value: String, label: String, color: Color, description: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.large, color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.glass(MaterialTheme.shapes.large).semantics { contentDescription = "$description: $value" },
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(label)
        }
    }
}

/** A/C on or off at a chosen temperature. */
@Composable
private fun ClimateTile(vm: CarViewModel) {
    val C = CommandCatalog
    val on = vm.acReported ?: (vm.lastSent["climate.ac"] == 1)
    val busy = vm.commandRunning(C.climateStart.key) || vm.commandRunning(C.climateStop.key)
    val temp = vm.climateTemp
    Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().glass(MaterialTheme.shapes.extraLarge)) {
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Climate", style = MaterialTheme.typography.titleMedium)
                Hint(vm.snapshot.interiorTempC?.let { "$it° inside" } ?: if (on) "On" else "Off")
            }
            IconButton(onClick = { vm.chooseClimateTemp(temp - 1) }, enabled = temp > 16) { Icon(Icons.Outlined.Remove, "Cooler") }
            Text("$temp°", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { vm.chooseClimateTemp(temp + 1) }, enabled = temp < 28) { Icon(Icons.Outlined.Add, "Warmer") }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else AppSwitch(
                    checked = on, enabled = vm.configured,
                    onCheckedChange = { vm.runCommand((if (it) C.climateStart else C.climateStop).key, if (it) temp else null, "climate.ac" to if (it) 1 else 0) },
                    modifier = Modifier.semantics { contentDescription = "Climate at $temp degrees" },
                )
            }
        }
    }
}

@Composable
private fun ControlTile(tile: HomeTile, vm: CarViewModel, modifier: Modifier) {
    val C = CommandCatalog
    val ctx = LocalContext.current
    when (tile) {
        HomeTile.DEFROST -> {
            val on = vm.defrostReported ?: (vm.lastSent["climate.defrost"] == 1)
            Tile("Defrost", if (on) "On" else "Off", DefrostIcon, on, vm.commandRunning(C.defrostFront.key), modifier) {
                if (on) vm.runCommand(C.climateStop.key, null, "climate.defrost" to 0)
                else vm.runCommand(C.defrostFront.key, null, "climate.defrost" to 1)
            }
        }
        HomeTile.DRIVER_SEAT -> {
            var choosing by remember { mutableStateOf(false) }
            val level = vm.snapshot.seatHeat["Front right"] ?: vm.lastSent["seat.frontRight"] ?: 0
            Box(modifier) {
                Tile(
                    "Driver seat", if (level > 0) "Heat $level" else "Off", Icons.Outlined.AirlineSeatReclineNormal, level > 0,
                    vm.commandRunning(C.seatRight.key), Modifier.fillMaxWidth(), warm = true,
                ) { choosing = true }
                DropdownMenu(choosing, { choosing = false }) {
                    listOf("Off", "Low (1)", "Medium (2)", "High (3)").forEachIndexed { i, label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            choosing = false
                            vm.runCommand(C.seatRight.key, i, "seat.frontRight" to i)
                        })
                    }
                }
            }
        }
        HomeTile.FIND -> {
            var choosing by remember { mutableStateOf(false) }
            Box(modifier) {
                Tile(
                    "Find", "Horn or lights", Icons.Outlined.Campaign, false,
                    listOf(C.findCar, C.findCarLights, C.findCarStop).any { vm.commandRunning(it.key) }, Modifier.fillMaxWidth(),
                ) { choosing = true }
                // A menu rather than a straight tap, so a stray touch can't sound the horn.
                DropdownMenu(choosing, { choosing = false }) {
                    listOf(
                        Triple("Lights only", C.findCarLights, "find.lights" to 1),
                        Triple("Horn and lights", C.findCar, "find.horn" to 1),
                        Triple("Stop", C.findCarStop, "find.horn" to 0),
                    ).forEach { (label, cmd, state) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { choosing = false; vm.runCommand(cmd.key, null, state) })
                    }
                }
            }
        }
        HomeTile.DIGITAL_KEY -> Tile("Digital key", "Open app", Icons.Outlined.Key, false, false, modifier) { dev.mgwidget.DigitalKey.open(ctx) }
        HomeTile.WAKE_CAR -> Tile("Wake car", "Live figures", Icons.Outlined.Sensors, false, vm.refreshing, modifier) { vm.refresh(live = true) }
    }
}

/** A square control: filled with colour while it is on. */
@Composable
private fun Tile(
    label: String, state: String, icon: ImageVector, on: Boolean, busy: Boolean, modifier: Modifier, warm: Boolean = false, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val content = if (!on) scheme.onSurface else if (warm) OnWarmFill else Color.White
    Surface(onClick = onClick, enabled = !busy, shape = MaterialTheme.shapes.large, color = Color.Transparent, contentColor = content,
        modifier = if (on) modifier.background(if (warm) SandFill else BlueFill, MaterialTheme.shapes.large) else modifier.glass(MaterialTheme.shapes.large),
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = content, strokeWidth = 2.dp)
            else Icon(icon, null, Modifier.size(24.dp), tint = if (on) content else if (warm) scheme.warm else scheme.primary)
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Text(state, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.75f), maxLines = 1)
            }
        }
    }
}

/** The latest result of these commands, only if it failed: success shows on the tile itself. */
@Composable
private fun CommandFailure(vm: CarViewModel, vararg infos: CommandInfo) {
    val (info, r) = infos.mapNotNull { i -> vm.commandResult(i.key)?.let { i to it } }.maxByOrNull { it.second.atMillis } ?: return
    if (!r.ok) ErrorBanner("${info.label}: ${r.summary}")
}

/** Everything the car reports that isn't on Home. */
@Composable
fun DetailsScreen(vm: CarViewModel) {
    val s = vm.snapshot
    ScreenColumn {
        vm.error?.let { ErrorBanner(it) }
        OpeningsCard(s)
        SectionCard("Tyres") {
            s.tyresKpa.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (k, v) -> Stat(k, v?.let { Units.pressure(it, vm.useMiles) } ?: "—", Modifier.weight(1f)) }
                }
            }
        }
        SectionCard("Car") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Mileage", s.mileageKm?.dist(vm.useMiles) ?: "—", Modifier.weight(1f))
                Stat("12 V battery", s.batteryVoltage?.let { "%.1f V".format(it) } ?: "—", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Inside", s.interiorTempC?.let { "$it °C" } ?: "—", Modifier.weight(1f))
                Stat("Outside", s.exteriorTempC?.let { "$it °C" } ?: "—", Modifier.weight(1f))
            }
        }
        SectionCard("Last update") {
            InfoRow("Car reported", timeText(s.statusTimeMillis))
            InfoRow("App checked", timeText(vm.lastFetch))
            AppButton(
                onClick = { vm.refresh(live = true) }, enabled = !vm.refreshing,                shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                if (vm.refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Outlined.Sensors, null)
                Spacer(Modifier.width(10.dp))
                Text("Wake car")
            }
            Hint("The app checks by itself without waking the car. Wake car asks it for live figures.")
        }
    }
}

/** Battery and range at a glance, with a mark at the maximum charge. For the blue wave headers. */
@Composable
fun BatteryHero(s: CarSnapshot, miles: Boolean) {
    val charging = s.charging?.isCharging == true
    val color = if (charging) Color(0xFFA6F2E2) else Color.White
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(s.socPercent?.toString() ?: "—", style = MaterialTheme.typography.displayLarge)
            Text(
                "%", style = MaterialTheme.typography.headlineSmall, color = HeaderMuted,
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
            )
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(bottom = 8.dp), horizontalAlignment = Alignment.End) {
                Text(s.rangeKm?.dist(miles) ?: "—", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (charging) Icon(Icons.Outlined.Bolt, null, Modifier.size(16.dp), tint = color)
                    Text(
                        if (charging) "Charging" else "Range",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (charging) color else HeaderMuted,
                    )
                }
            }
        }
        val level by animateFloatAsState((s.socPercent ?: 0) / 100f, tween(700), label = "battery")
        val target = s.charging?.targetSocPercent?.takeIf { it < 100 }
        Box(
            Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.24f)),
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(level).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color))),
            )
            if (target != null) {
                Row(Modifier.fillMaxSize()) {
                    Spacer(Modifier.weight(target / 100f))
                    Box(Modifier.width(3.dp).fillMaxHeight().background(CarColors.Caliper))
                    Spacer(Modifier.weight(1f - target / 100f))
                }
            }
        }
        val c = s.charging
        Text(
            listOfNotNull(
                when {
                    charging -> c?.remainingMinutes?.let { "${it / 60} h ${it % 60} min to go" } ?: "Charging"
                    c?.pluggedIn == true -> "Plugged in, not charging"
                    c?.pluggedIn == false -> "Not plugged in"
                    else -> null
                },
                target?.let { "charges to $it%" },
            ).joinToString(" · ").ifEmpty { "Charging status not reported" },
            style = MaterialTheme.typography.bodySmall, color = HeaderMuted,
        )
    }
}

/** One wide button: shows the lock state, and tapping it does the opposite (after asking). */
@Composable
fun LockBar(vm: CarViewModel) {
    var asking by remember { mutableStateOf(false) }
    val status = vm.snapshot.lockStatus
    val locked = status == 1
    val busy = vm.commandRunning
    val unlockNext = locked
    val content = if (status == 0) OnOrange else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = { if (unlockNext && !vm.confirmUnlock) vm.unlock() else asking = true },
        enabled = !busy && vm.configured,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = content,
        modifier = Modifier.fillMaxWidth().then(
            if (status == 0) Modifier.background(OrangeFill, CircleShape) else Modifier.glass(CircleShape),
        ),
    ) {
        Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(CircleShape)
                    .background(if (locked) BlueFill else SolidColor(content.copy(alpha = 0.14f))),
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (locked) Color.White else content
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = tint, strokeWidth = 2.5.dp)
                else Icon(if (status == 0) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null, tint = tint)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (status) { 1 -> "Locked"; 0 -> "Unlocked"; else -> "Lock state unknown" },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    when {
                        busy -> vm.commandStatus
                        unlockNext -> "Tap to unlock"
                        else -> "Tap to lock"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.75f),
                )
            }
        }
    }
    if (!busy && vm.commandStatus.startsWith("Failed")) {
        ErrorBanner("${vm.commandStatus} · ${timeText(vm.commandStatusTime)}")
    }
    if (asking) LockConfirm(vm, lock = !unlockNext) { asking = false }
}

@Composable
fun LockConfirm(vm: CarViewModel, lock: Boolean, onDismiss: () -> Unit) {
    if (lock) ConfirmDialog("Lock ${vm.vehicleName}?", null, "Lock", { vm.lock() }, onDismiss)
    else ConfirmDialog("Unlock ${vm.vehicleName}?", "Make sure you're near the car.", "Unlock", { vm.unlock() }, onDismiss)
}

/** What is open, in one line; tap for every door and window. */
@Composable
private fun OpeningsCard(s: CarSnapshot) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val open = s.openParts()
    val reported = s.closures().values.any { it != null }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().glass(MaterialTheme.shapes.extraLarge)) {
        Column {
            Row(
                Modifier.clickable { expanded = !expanded }.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = when {
                    !reported -> MaterialTheme.colorScheme.onSurfaceVariant
                    open.isEmpty() -> MaterialTheme.colorScheme.ok
                    else -> MaterialTheme.colorScheme.tertiary
                }
                Icon(if (reported && open.isEmpty()) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = tint)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            !reported -> "Doors and windows not reported"
                            open.isEmpty() -> "Doors and windows closed"
                            else -> "Open: " + open.joinToString(", ")
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (s.closures().values.any { it == null } && reported) Hint("Some aren't reported by the car")
                }
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Hide list" else "Show list")
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.closures().forEach { (k, v) ->
                        InfoRow(k, openClosed(v), if (v != null && v != 0) MaterialTheme.colorScheme.tertiary else Color.Unspecified)
                    }
                }
            }
        }
    }
}

/** Every door, window and lid with its reported code (0 closed, 1 open, null not reported). */
fun CarSnapshot.closures(): Map<String, Int?> =
    doors.mapKeys { "${it.key} door" } + mapOf("Bonnet" to bonnet, "Boot" to boot) +
        windows.mapKeys { "${it.key} window" } + mapOf("Sunroof" to sunroof)

/** Anything not reported as closed, including codes the app doesn't know, so nothing open is hidden. */
fun CarSnapshot.openParts(): List<String> = closures().filterValues { it != null && it != 0 }.keys.toList()
