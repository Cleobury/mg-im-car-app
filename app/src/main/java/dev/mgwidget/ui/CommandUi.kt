package dev.mgwidget.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mgwidget.CommandInfo

/**
 * A button that sends one command. Commands that open the car ask first.
 * Shows a spinner while the car is answering.
 */
@Composable
fun CommandButton(
    vm: CarViewModel,
    info: CommandInfo,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String = info.label,
    arg: Int? = null,
    outlined: Boolean = false,
) {
    var asking by remember { mutableStateOf(false) }
    val running = vm.commandRunning(info.key)
    val onClick = { if (info.opensCar) asking = true else vm.runCommand(info.key, arg) }
    val content: @Composable () -> Unit = {
        if (running) {
            CircularProgressIndicator(Modifier.size(18.dp), color = androidx.compose.material3.LocalContentColor.current, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (outlined) {
        AppButton(onClick = onClick, enabled = !running && vm.configured, modifier = modifier) { content() }
    } else {
        AppButton(onClick = onClick, enabled = !running && vm.configured, accent = true, modifier = modifier) { content() }
    }
    if (asking) {
        ConfirmDialog(
            "${info.label}?",
            "This opens part of ${vm.vehicleName}.",
            "Send",
            { vm.runCommand(info.key, arg) },
            { asking = false },
        )
    }
}

/** The latest result of any of [infos]: "Start A/C: Sent · 4.2 s" or the error with its code. */
@Composable
fun CommandResultLine(vm: CarViewModel, vararg infos: CommandInfo) {
    val latest = infos.mapNotNull { i -> vm.commandResult(i.key)?.let { i to it } }.maxByOrNull { it.second.atMillis } ?: return
    val (info, r) = latest
    Text(
        "${info.label}: ${r.summary} · %.1f s · ${timeText(r.atMillis)}".format(r.elapsedMs / 1000.0),
        style = MaterialTheme.typography.bodySmall,
        color = if (r.ok) MaterialTheme.colorScheme.ok else MaterialTheme.colorScheme.error,
    )
}

/** "Car reports: On", "Last sent: Off" or "State unknown" for a toggle. */
private fun stateLine(reported: Boolean?, lastSent: Boolean?): String = when {
    reported != null -> "Reported: " + if (reported) "On" else "Off"
    lastSent != null -> "Last sent: " + if (lastSent) "On" else "Off"
    else -> "State unknown"
}

/**
 * An on/off control. Shows the car's reported state, or the last state the app sent when the car
 * doesn't report it, and sends [onInfo] or [offInfo] for the opposite. Commands that open the car ask first.
 */
@Composable
fun CommandToggle(
    vm: CarViewModel,
    label: String,
    stateKey: String,
    reported: Boolean?,
    onInfo: CommandInfo,
    offInfo: CommandInfo,
    onArg: Int? = null,
    offArg: Int? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    warm: Boolean = false,
) {
    val lastSent = vm.lastSent[stateKey]?.let { it != 0 }
    val current = reported ?: lastSent ?: false
    val running = vm.commandRunning(onInfo.key) || vm.commandRunning(offInfo.key)
    var asking by remember { mutableStateOf<CommandInfo?>(null) }

    fun send(turnOn: Boolean) {
        val info = if (turnOn) onInfo else offInfo
        if (info.opensCar) asking = info
        else vm.runCommand(info.key, if (turnOn) onArg else offArg, state = stateKey to (if (turnOn) 1 else 0))
    }

    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        icon?.let {
            Icon(it, null, Modifier.size(24.dp), tint = if (!current) MaterialTheme.colorScheme.onSurfaceVariant else if (warm) MaterialTheme.colorScheme.warm else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
        }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                stateLine(reported, lastSent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (running) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        AppSwitch(
            checked = current,
            onCheckedChange = { send(it) },
            enabled = enabled && !running && vm.configured,
            warm = warm,
        )
    }
    asking?.let { info ->
        ConfirmDialog(
            "${info.label}?",
            "This opens part of ${vm.vehicleName}.",
            "Send",
            { vm.runCommand(info.key, onArg, state = stateKey to 1) },
            { asking = null },
        )
    }
}

/**
 * Off / 1 / 2 / 3 selector for a seat. The selected segment is the car's reported level, or the last
 * level sent when the car doesn't report it.
 */
@Composable
fun LevelSelector(vm: CarViewModel, label: String, stateKey: String, reported: Int?, info: CommandInfo, warm: Boolean = false) {
    val last = vm.lastSent[stateKey]
    val current = reported ?: last
    val running = vm.commandRunning(info.key)
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    reported != null -> "Reported: " + if (reported == 0) "Off" else "level $reported"
                    last != null -> "Last sent: " + if (last == 0) "Off" else "level $last"
                    else -> "State unknown"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (running) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
    val levels = listOf(0 to "Off", 1 to "1", 2 to "2", 3 to "3")
    Segments(levels, current, enabled = !running && vm.configured, warm = warm && current != 0) { level ->
        if (current != level) vm.runCommand(info.key, level, state = stateKey to level)
    }
}
