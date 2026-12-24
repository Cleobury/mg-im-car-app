package dev.mgwidget.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mgwidget.Efficiency
import dev.mgwidget.Units
import dev.mgwidget.Usage

/** The registration as a yellow number plate; tap to change or copy it. */
@Composable
fun NumberPlate(vm: CarViewModel, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    val reg = vm.registration
    if (reg == null) {
        TextButton(onClick = { editing = true }, modifier = modifier) { Text("Add reg") }
    } else {
        Surface(
            onClick = { editing = true },
            modifier = modifier,
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFFFD307),
            contentColor = Color.Black,
            border = BorderStroke(1.5.dp, Color.Black),
        ) {
            Text(
                reg,
                fontFamily = Poppins,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
    if (editing) RegistrationDialog(vm) { editing = false }
}

@Composable
fun RegistrationDialog(vm: CarViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(vm.registration.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registration") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.uppercase().take(12) },
                singleLine = true,
                label = { Text("Number plate") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { vm.saveRegistration(text); onDismiss() }) { Text("Save") } },
        dismissButton = {
            Row {
                vm.registration?.let { reg ->
                    TextButton(onClick = { copy(ctx, "Registration", reg); onDismiss() }) { Text("Copy") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun EfficiencyScreen(vm: CarViewModel) {
    val log = vm.history
    val now = System.currentTimeMillis()
    ScreenColumn {
        SectionCard("Since the last charge") {
            UsageStats(remember(log) { Efficiency.stretches(log).lastOrNull() ?: Usage() }, vm)
        }
        SectionCard("Last 7 days") { UsageStats(remember(log) { Efficiency.lastDays(log, 7, now) }, vm) }
        SectionCard("Last 30 days") { UsageStats(remember(log) { Efficiency.lastDays(log, 30, now) }, vm) }
        SectionCard("Everything recorded") { UsageStats(remember(log) { Efficiency.total(log) }, vm) }
        SectionCard("Recorded changes") {
            if (log.isEmpty()) {
                Note("Nothing yet. A line is added each time the car reports a new mileage, range or battery %. Wake car on Home asks it now.")
            }
            log.takeLast(LOG_ROWS).asReversed().forEach { r ->
                InfoRow(
                    timeText(r.timeMillis),
                    listOfNotNull(r.odometerKm.dist(vm.useMiles), r.rangeKm?.let { "${it.dist(vm.useMiles)} range" }, r.socPercent?.let { "$it%" })
                        .joinToString(" · "),
                )
            }
            if (log.size > LOG_ROWS) Note("Showing the latest $LOG_ROWS of ${log.size}.")
        }
        Note(
            "Worked out from the odometer and the battery % used, taking the battery as ${vm.batteryKwh} kWh (change it in Settings). " +
                "Battery used while parked counts; charging is left out. The car gives battery as whole percentages, so longer distances are more accurate.",
        )
    }
}

/** The figures for one period, or what is still needed before there are any. */
@Composable
private fun UsageStats(u: Usage, vm: CarViewModel) {
    val rate = u.kmPerKwh(vm.batteryKwh)
    if (rate == null) {
        Text("${u.distanceKm.dist(vm.useMiles)} recorded", style = MaterialTheme.typography.titleLarge)
        Hint("Efficiency appears after ${Usage.MIN_SOC_USED}% of battery has been used on recorded drives (${u.socUsed.coerceAtLeast(0)}% so far).")
        return
    }
    val (figure, unit) = Units.efficiency(rate, vm.useMiles).split(" ")
    Row(verticalAlignment = Alignment.Bottom) {
        Text(figure, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.ok)
        Text(
            unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 9.dp),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("Driven", u.distanceKm.dist(vm.useMiles), Modifier.weight(1f))
        Stat("Battery used", "${u.socUsed}%", Modifier.weight(1f))
        Stat("Full charge", (rate * vm.batteryKwh).dist(vm.useMiles), Modifier.weight(1f))
    }
    u.rangeAccuracyPercent?.let {
        Hint("You drove ${u.distanceKm.dist(vm.useMiles)} while the displayed range fell ${u.rangeUsedKm.dist(vm.useMiles)}: $it% of what it promised.")
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private const val LOG_ROWS = 50
