package dev.mgwidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import dev.mgwidget.CommandCatalog
import dev.mgwidget.lockText

@Composable
fun ControlsScreen(vm: CarViewModel) {
    var confirmLock by remember { mutableStateOf<Boolean?>(null) } // true = lock, false = unlock

    ScreenColumn {
        SectionCard(lockText(vm.snapshot.lockStatus), trailing = {
            if (vm.commandRunning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else TextButton(onClick = { vm.checkLockState() }) { Text("Check now") }
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Lock", Icons.Outlined.Lock, !vm.commandRunning, Modifier.weight(1f)) { confirmLock = true }
                BigButton("Unlock", Icons.Outlined.LockOpen, !vm.commandRunning, Modifier.weight(1f), accent = true) {
                    if (vm.confirmUnlock) confirmLock = false else vm.unlock()
                }
            }
            Hint(vm.commandStatus + (if (vm.commandStatusTime > 0) " · ${timeText(vm.commandStatusTime)}" else "") + ". Check now wakes the car.")
        }

        FindMyCarCard(vm)
        DigitalKeyCard()
    }

    confirmLock?.let { lock -> LockConfirm(vm, lock) { confirmLock = null } }
}

@Composable
private fun BigButton(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit,
) {
    AppButton(onClick, modifier.height(62.dp), accent, enabled, MaterialTheme.shapes.large) {
        Icon(icon, null)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

/** Opens the official app for its BLE digital key (keyless entry and start). */
@Composable
fun DigitalKeyCard() {
    val ctx = LocalContext.current
    val pkg = dev.mgwidget.DigitalKey.packageName(ctx)
    val name = dev.mgwidget.DigitalKey.appLabel(ctx, pkg) ?: "MG i-SMART"
    SectionCard("Digital key") {
        Hint("Keyless entry and start, in the official app.")
        AppButton(
            onClick = { dev.mgwidget.DigitalKey.open(ctx) },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Outlined.Key, null)
            Spacer(Modifier.width(10.dp))
            Text("Open $name")
        }
    }
}

/** Horn and lights, used on Controls and on the Map screen. */
@Composable
fun FindMyCarCard(vm: CarViewModel) {
    val C = CommandCatalog
    SectionCard("Find my car") {
        CommandToggle(vm, "Horn and lights", "find.horn", null, C.findCar, C.findCarStop, icon = Icons.Outlined.Campaign)
        CommandToggle(vm, "Lights only", "find.lights", null, C.findCarLights, C.findCarStop, icon = Icons.Outlined.Lightbulb)
        Hint("Stops by itself after a short time.")
        CommandResultLine(vm, C.findCar, C.findCarLights, C.findCarStop)
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
