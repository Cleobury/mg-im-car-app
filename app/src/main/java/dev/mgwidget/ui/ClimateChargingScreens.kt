package dev.mgwidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Window
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.mgwidget.ClimateScheme
import dev.mgwidget.CommandCatalog
import dev.mgwidget.CommandInfo
import dev.mgwidget.ScheduleMode
import dev.mgwidget.scheduleArg
import kotlin.math.roundToInt

// ------------------------------------------------------------------------- Climate

/** The climate features the official iSmart app offers on the IM6. */
@Composable
fun ClimateScreen(vm: CarViewModel) {
    val s = vm.snapshot
    val C = CommandCatalog
    ScreenColumn {
        vm.error?.let { ErrorBanner(it) }
        SectionCard("Cabin", trailing = { RefreshButton(vm) { vm.refresh(live = true) } }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Inside", s.interiorTempC?.let { "$it °C" } ?: "—", Modifier.weight(1f))
                Stat("Outside", s.exteriorTempC?.let { "$it °C" } ?: "—", Modifier.weight(1f))
                Stat(
                    "Climate",
                    when (s.remoteClimateStatus) { null -> "—"; 0 -> "Off"; else -> "On" },
                    Modifier.weight(1f),
                )
            }
            Hint("Reported ${timeText(s.statusTimeMillis)}. Refresh wakes the car.")
        }

        SectionCard("A/C") {
            val temp = vm.climateTemp
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                AppIconButton(onClick = { vm.chooseClimateTemp(temp - 1) }, enabled = temp > 16, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.Remove, "Cooler") }
                Text("$temp°", style = MaterialTheme.typography.displayLarge)
                AppIconButton(onClick = { vm.chooseClimateTemp(temp + 1) }, enabled = temp < 28, modifier = Modifier.size(56.dp)) { Icon(Icons.Outlined.Add, "Warmer") }
            }
            if (vm.climateScheme == ClimateScheme.STANDARD) {
                Hint("Airflow")
                val speeds = listOf(1 to "Low", 2 to "Medium", 3 to "High")
                Segments(speeds, vm.airflow) { vm.chooseAirflow(it) }
            } else {
                Hint("IM climate scheme: the car sets the airflow itself.")
            }
            CommandToggle(vm, "A/C", "climate.ac", vm.acReported, C.climateStart, C.climateStop, onArg = temp, icon = Icons.Outlined.AcUnit)
            Hint("To send a new temperature or airflow, turn A/C off and on again.")
            CommandResultLine(vm, C.climateStart, C.climateStop)
        }

        SectionCard("Air and windscreen") {
            CommandToggle(vm, "Windscreen defrost", "climate.defrost", vm.defrostReported, C.defrostFront, C.climateStop, icon = DefrostIcon)
            CommandToggle(vm, "Fan only (no A/C)", "climate.fan", vm.fanReported, C.climateFan, C.climateStop, icon = Icons.Outlined.Air)
            val windowsOpen = s.windows.values.filterNotNull().takeIf { it.isNotEmpty() }?.any { it == 1 }
            CommandToggle(vm, "Window ventilation", "windows.vent", windowsOpen, C.windowsVent, C.windowsClose, icon = Icons.Outlined.Window)
            Hint("Window ventilation opens the windows slightly, after asking. Off closes them all.")
            CommandResultLine(vm, C.defrostFront, C.climateFan, C.climateStop, C.windowsVent, C.windowsClose)
        }

        SectionCard("Heated seats and wheel") {
            LevelSelector(vm, "Front right (driver)", "seat.frontRight", s.seatHeat["Front right"], C.seatRight, warm = true)
            LevelSelector(vm, "Front left (passenger)", "seat.frontLeft", s.seatHeat["Front left"], C.seatLeft, warm = true)
            CommandToggle(vm, "Rear right", "seat.rearRight", s.seatHeat["Rear right"]?.let { it > 0 }, C.seatRearRight, C.seatRearRight, onArg = 3, offArg = 0, warm = true)
            CommandToggle(vm, "Rear left", "seat.rearLeft", s.seatHeat["Rear left"]?.let { it > 0 }, C.seatRearLeft, C.seatRearLeft, onArg = 3, offArg = 0, warm = true)
            CommandToggle(vm, "Steering wheel", "wheel", s.steeringHeatLevel?.let { it > 0 }, C.wheelOn, C.wheelOff, warm = true)
            Hint("The wheel switches itself off after about 10 minutes.")
            CommandResultLine(vm, C.seatRight, C.seatLeft, C.seatRearRight, C.seatRearLeft, C.wheelOn, C.wheelOff)
        }

        SectionCard("Seat ventilation") {
            LevelSelector(vm, "Front right (driver)", "vent.frontRight", s.seatVent["Front right"], C.ventRight)
            LevelSelector(vm, "Front left (passenger)", "vent.frontLeft", s.seatVent["Front left"], C.ventLeft)
            CommandResultLine(vm, C.ventRight, C.ventLeft)
        }

    }
}

// ------------------------------------------------------------------------ Charging

/** Battery readings plus the charging controls the official app offers on the IM6. */
@Composable
fun ChargingScreen(vm: CarViewModel) {
    val s = vm.snapshot
    val c = s.charging
    val C = CommandCatalog
    ScreenColumn {
        vm.error?.let { ErrorBanner(it) }
        SectionCard(
            when { c == null -> "Battery"; c.isCharging -> "Charging now"; c.pluggedIn == true -> "Plugged in"; else -> "Not charging" },
            trailing = { RefreshButton(vm) { vm.refreshCharging() } },
        ) {
            if (c == null) {
                Hint("No battery data yet. Tap refresh (this wakes the car).")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat("Time to full", c.remainingMinutes?.let { "${it / 60} h ${it % 60} m" } ?: "—", Modifier.weight(1f))
                    Stat("Power", c.powerKw?.let { "%.1f kW".format(it) } ?: "—", Modifier.weight(1f))
                    Stat("Plugged in", c.pluggedIn?.let { if (it) "Yes" else "No" } ?: "—", Modifier.weight(1f))
                }
            }
            CommandToggle(vm, "Charging", "charging", c?.isCharging?.takeIf { c.chargingStatusCode != null }, C.chargeStart, C.chargeStop, icon = Icons.Outlined.Bolt)
            CommandResultLine(vm, C.chargeStart, C.chargeStop)
        }

        SectionCard("Maximum charge") {
            var target by rememberSaveable { mutableIntStateOf((c?.targetSocPercent ?: 80).coerceIn(40, 100)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$target%", Modifier.weight(1f), style = MaterialTheme.typography.displayMedium)
                Hint("Car is set to ${c?.targetSocPercent?.let { "$it%" } ?: "an unknown level"}")
            }
            AppSlider(
                value = target.toFloat(), onValueChange = { target = (it / 10).roundToInt() * 10 },
                range = 40f..100f, steps = 5,
            )
            CommandButton(vm, C.targetSoc, Modifier.fillMaxWidth(), label = "Send $target% to the car", arg = target)
            CommandResultLine(vm, C.targetSoc)
        }

        ScheduleCard(vm, c)
    }
}

@Composable
private fun ScheduleCard(vm: CarViewModel, c: dev.mgwidget.ChargeSnapshot?) {
    val C = CommandCatalog
    val ctx = LocalContext.current
    SectionCard("Scheduled charging") {
        InfoRow("Car's schedule", scheduleText(c))

        var mode by rememberSaveable {
            mutableIntStateOf(c?.scheduleMode?.takeIf { it == ScheduleMode.UNTIL_TARGET } ?: ScheduleMode.BETWEEN_TIMES)
        }
        var start by rememberSaveable { mutableIntStateOf(c?.scheduleStartMinutes ?: (0 * 60 + 30)) }
        var end by rememberSaveable { mutableIntStateOf(c?.scheduleEndMinutes ?: (7 * 60 + 30)) }

        val modes = listOf(ScheduleMode.BETWEEN_TIMES to "Between times", ScheduleMode.UNTIL_TARGET to "Until max charge")
        Segments(modes, mode) { mode = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(
                onClick = { pickTime(ctx, start) { start = it } },
                modifier = Modifier.weight(1f),
            ) { Text("Start ${hhmm(start)}") }
            AppButton(
                onClick = { pickTime(ctx, end) { end = it } },
                enabled = mode == ScheduleMode.BETWEEN_TIMES,
                modifier = Modifier.weight(1f),
            ) { Text("End ${hhmm(end)}") }
        }
        CommandToggle(
            vm, "Schedule", "schedule", c?.scheduleMode?.let { it != ScheduleMode.OFF },
            C.scheduleSet, C.scheduleOff, onArg = scheduleArg(mode, start, end),
        )
        CommandButton(vm, C.scheduleSet, Modifier.fillMaxWidth(), Icons.Filled.Schedule, label = "Save these times", arg = scheduleArg(mode, start, end), outlined = true)
        Hint("\"Until max charge\" starts at the start time and stops at the maximum charge above. Times are the car's local time.")
        CommandResultLine(vm, C.scheduleSet, C.scheduleOff)
    }
}

private fun scheduleText(c: dev.mgwidget.ChargeSnapshot?): String {
    val m = c?.scheduleMode ?: return "—"
    val st = c.scheduleStartMinutes?.let { hhmm(it) } ?: "?"
    val sp = c.scheduleEndMinutes?.let { hhmm(it) } ?: "?"
    return when (m) {
        ScheduleMode.OFF -> "Off"
        ScheduleMode.BETWEEN_TIMES -> "$st to $sp"
        ScheduleMode.UNTIL_TARGET -> "From $st until max charge"
        else -> "Code $m ($st to $sp)"
    }
}

private fun hhmm(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun pickTime(ctx: android.content.Context, current: Int, onPicked: (Int) -> Unit) {
    android.app.TimePickerDialog(
        ctx, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60,
        android.text.format.DateFormat.is24HourFormat(ctx),
    ).show()
}
