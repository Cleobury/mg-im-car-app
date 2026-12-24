package dev.mgwidget.ui

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mgwidget.CommandCatalog
import dev.mgwidget.CommandInfo

/**
 * Everything the car reports, raw, plus a test button per wired remote command.
 * Credentials and the session token are never shown here or included in the shared report.
 */
@Composable
fun DiagnosticsScreen(vm: CarViewModel) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf<CommandInfo?>(null) }

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(onClick = { vm.diagFetchAll() }, accent = true, modifier = Modifier.weight(1f)) {
                Text("Fetch everything")
            }
            AppButton(onClick = { copy(ctx, "MG diagnostics", vm.diagReport()) }) {
                Icon(Icons.Filled.ContentCopy, "Copy all", Modifier.size(18.dp))
            }
            AppButton(onClick = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "MG Car Keys diagnostics")
                    .putExtra(Intent.EXTRA_TEXT, vm.diagReport())
                ctx.startActivity(Intent.createChooser(send, "Share diagnostics"))
            }) {
                Icon(Icons.Filled.Share, "Share all", Modifier.size(18.dp))
            }
        }
        Text(
            "Fetching live data wakes the car. The cached status doesn't. The report never includes your password or session token.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionCard("Data the car reports") {
            listOf(
                CarViewModel.DIAG_CACHED,
                CarViewModel.DIAG_STATUS,
                CarViewModel.DIAG_MGMT,
                CarViewModel.DIAG_CHARGE_STATUS,
                CarViewModel.DIAG_VEHICLES,
            ).forEachIndexed { i, key ->
                if (i > 0) HorizontalDivider()
                DiagRow(vm, key, label = key.substringAfter(' ')) { vm.diagFetch(key) }
            }
        }

        SectionCard("Remote command tests") {
            Text(
                "Each button sends the real command to the car and shows the reply and how long it took.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CommandCatalog.wired.forEachIndexed { i, cmd ->
                if (i > 0) HorizontalDivider()
                DiagRow(vm, "cmd:${cmd.key}", label = cmd.label) {
                    if (cmd.key == "lockState") vm.diagTest(cmd.key) else confirm = cmd
                }
            }
        }

        SectionCard("Climate scheme") {
            Text(
                "How A/C, ventilation and defrost commands are built. Standard uses param 19 as the airflow speed " +
                    "(community client). IM sends param 19 as a mode with A/C on, as Home Assistant does for the MG IM5. " +
                    "Try Start A/C with each and keep the one where the car follows the temperature.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val schemes = dev.mgwidget.ClimateScheme.entries
            Segments(schemes.map { it to it.label }, vm.climateScheme) { vm.chooseClimateScheme(it) }
        }

        CommandCatalog.offeredGroups.forEach { (group, cmds) ->
            SectionCard(group) {
                cmds.forEachIndexed { i, cmd ->
                    if (i > 0) HorizontalDivider()
                    val label = cmd.label + (cmd.defaultArg?.let { " (sends $it)" } ?: "")
                    DiagRow(vm, "cmd:${cmd.key}", label = label, note = cmd.note) {
                        confirm = cmd
                    }
                }
            }
        }

        SectionCard("Saved status (last reply)") { JsonBlock(vm.savedStatusJson()) }
        SectionCard("Saved battery data (last reply)") { JsonBlock(vm.savedChargeJson()) }
    }

    confirm?.let { cmd ->
        ConfirmDialog(
            "Test \"${cmd.label}\"?",
            "This sends the real command to ${vm.vehicleName}." +
                if (cmd.opensCar) " It opens part of the car." else "",
            "Send",
            {
                if (cmd in CommandCatalog.wired) vm.diagTest(cmd.key) else vm.runCommand(cmd.key, cmd.defaultArg)
            },
            { confirm = null },
        )
    }
}

@Composable
private fun DiagRow(
    vm: CarViewModel,
    key: String,
    label: String,
    note: String? = null,
    onRun: () -> Unit,
) {
    val ctx = LocalContext.current
    val result = vm.diag[key]
    val running = vm.diagRunning[key] == true
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (running) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onRun) { Icon(Icons.Filled.PlayArrow, "Run $label") }
            }
        }
        if (result != null) {
            Text(
                "${result.summary} · ${result.elapsedMs} ms · ${timeText(result.atMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (result.ok) MaterialTheme.colorScheme.ok else MaterialTheme.colorScheme.error,
            )
            result.body?.let { body ->
                Row {
                    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide JSON" else "Show JSON") }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { copy(ctx, label, body) }) { Text("Copy") }
                }
                if (expanded) JsonBlock(body)
            }
        }
    }
}

@Composable
private fun JsonBlock(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
            )
        }
    }
}
