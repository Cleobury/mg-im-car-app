package dev.mgwidget.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.mgwidget.CarWidgetProvider
import dev.mgwidget.LoginResult
import dev.mgwidget.R
import dev.mgwidget.Region
import dev.mgwidget.Regions
import dev.mgwidget.SaicApiException
import dev.mgwidget.SaicClient
import dev.mgwidget.Store
import dev.mgwidget.Vehicle
import dev.mgwidget.WidgetRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: CarViewModel, onSignedIn: () -> Unit, onDiagnostics: () -> Unit) {
    val ctx = LocalContext.current
    var confirmSignOut by remember { mutableStateOf(false) }
    ScreenColumn {
        if (vm.configured) {
            SectionCard("Car") {
                InfoRow("Signed in to", vm.vehicleName)
                InfoRow("Server", Regions.byKey(Store(ctx).regionKey).label)
                RegistrationSetting(vm)
                BatterySizeSetting(vm)
                Text(
                    "Sign in again below to change car or password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SectionCard("Options") {
                var confirm by remember { mutableStateOf(vm.confirmUnlock) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ask before unlocking (widget and app)", Modifier.weight(1f))
                    AppSwitch(checked = confirm, onCheckedChange = { confirm = it; vm.confirmUnlock = it })
                }
                Text("Theme", style = MaterialTheme.typography.bodyMedium)
                val modes = listOf("dark" to "Dark", "light" to "Light", "system" to "System")
                Segments(modes, vm.themeMode) { vm.setTheme(it) }
                Text("Distance units", style = MaterialTheme.typography.bodyMedium)
                val units = listOf(true to "Miles", false to "Kilometres")
                Segments(units, vm.useMiles) { vm.setMiles(it) }
                BackgroundRefreshSetting()
                KeyAppSetting()
                AppButton(onClick = {
                    val manager = AppWidgetManager.getInstance(ctx)
                    if (manager.isRequestPinAppWidgetSupported) {
                        manager.requestPinAppWidget(ComponentName(ctx, CarWidgetProvider::class.java), null, null)
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Add widget to homescreen") }
            }
        }

        SignInCard(onSaved = { vm.reloadFromStore(); vm.refresh(live = false); onSignedIn() })

        AppButton(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) { Text("Diagnostics") }

        if (vm.configured) {
            TextButton(onClick = { confirmSignOut = true }) {
                Text("Sign out and forget this car", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            "Sign out?", "Removes your stored email, password, car, registration and recorded mileage history from this phone.", "Sign out",
            { vm.signOut() }, { confirmSignOut = false },
        )
    }
}

@Composable
private fun RegistrationSetting(vm: CarViewModel) {
    var editing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Registration: ${vm.registration ?: "not set"}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { editing = true }) { Text(if (vm.registration == null) "Add" else "Change") }
    }
    if (editing) RegistrationDialog(vm) { editing = false }
}

/** Saved as you type, once it is a believable size. */
@Composable
private fun BatterySizeSetting(vm: CarViewModel) {
    var text by remember { mutableStateOf(vm.batteryKwh.toString()) }
    val valid = { s: String -> s.replace(',', '.').toDoubleOrNull()?.takeIf { it in 20.0..200.0 } }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; valid(it)?.let(vm::saveBatteryKwh) },
        label = { Text("Usable battery size (kWh), for efficiency") },
        isError = valid(text) == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignInCard(onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf(store.email.orEmpty()) }
    // Held only in memory while typing; never logged, never pre-filled from storage.
    var password by remember { mutableStateOf("") }
    val regionOptions = listOf<Region?>(null) + Regions.all
    var region by remember { mutableStateOf<Region?>(null) }
    var regionMenu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var vehicles by remember { mutableStateOf<List<Vehicle>>(emptyList()) }
    var selected by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<Pair<Region, LoginResult>?>(null) }

    SectionCard(if (store.isConfigured) "Sign in again" else "Sign in") {
        Text(ctx.getString(R.string.setup_intro), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("MG iSmart email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        ExposedDropdownMenuBox(expanded = regionMenu, onExpandedChange = { regionMenu = it }) {
            OutlinedTextField(
                value = region?.label ?: "Auto-detect (recommended)",
                onValueChange = {}, readOnly = true, label = { Text("Region") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(regionMenu) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = regionMenu, onDismissRequest = { regionMenu = false }) {
                regionOptions.forEach { r ->
                    DropdownMenuItem(
                        text = { Text(r?.label ?: "Auto-detect (recommended)") },
                        onClick = { region = r; regionMenu = false },
                    )
                }
            }
        }
        AppButton(
            onClick = {
                val user = email.trim()
                val pass = password
                if (user.isEmpty() || pass.isEmpty()) {
                    message = "Enter your MG iSmart email and password."
                    return@AppButton
                }
                busy = true
                message = "Signing in…"
                val candidates = region?.let { listOf(it) } ?: Regions.all
                scope.launch {
                    try {
                        val (found, login, list) = withContext(Dispatchers.IO) {
                            var hit: Triple<Region, LoginResult, List<Vehicle>>? = null
                            for (r in candidates) {
                                withContext(Dispatchers.Main) { message = "Trying ${r.label}…" }
                                try {
                                    val client = SaicClient(r)
                                    val l = client.login(user, pass)
                                    hit = Triple(r, l, client.listVehicles())
                                    break
                                } catch (e: SaicApiException) {
                                    // Account not on this backend: try the next. Anything else is a real answer.
                                    if (!Regions.isNotRegistered(e) || candidates.size == 1) throw e
                                }
                            }
                            hit ?: throw SaicApiException(
                                "No MG server recognised this account (tried ${candidates.size}).", 1000036,
                            )
                        }
                        region = found
                        pending = found to login
                        vehicles = list
                        selected = 0
                        message = if (list.isEmpty()) {
                            "Signed in, but no vehicles were found on this account."
                        } else {
                            "Signed in on ${found.label}. Choose your car and tap Save."
                        }
                    } catch (e: SaicApiException) {
                        message = "Sign-in failed: ${e.message} (code ${e.code})"
                    } catch (e: Exception) {
                        message = "Sign-in failed: ${e.javaClass.simpleName}"
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            accent = true,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Sign in") }

        vehicles.forEachIndexed { i, v ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selected = i },
            ) {
                RadioButton(selected = selected == i, onClick = { selected = i })
                Text("${v.name} (…${v.vin.takeLast(6)})")
            }
        }
        if (vehicles.isNotEmpty() && pending != null) {
            AppButton(
                onClick = {
                    val (r, login) = pending ?: return@AppButton
                    val v = vehicles[selected]
                    store.email = email.trim()
                    store.password = password
                    store.regionKey = r.key
                    store.token = login.token
                    store.tokenExpiry = login.expiresAtMillis
                    if (store.vin != v.vin) {
                        store.lastStatusJson = null
                        store.lastChargeJson = null
                    }
                    store.vin = v.vin
                    store.vehicleName = v.name
                    store.setStatus("Ready")
                    password = ""
                    vehicles = emptyList()
                    pending = null
                    message = "Saved."
                    WidgetRenderer.updateAll(ctx)
                    dev.mgwidget.BackgroundRefresh.schedule(ctx)
                    onSaved()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}


/** How often the widget refreshes in the background, and whether that wakes the car. */
@Composable
private fun BackgroundRefreshSetting() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var minutes by remember { mutableStateOf(store.refreshMinutes) }
    var wake by remember { mutableStateOf(store.refreshWakesCar) }

    Text("Background refresh (widget)", style = MaterialTheme.typography.bodyMedium)
    val options = listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 60 to "1 hour")
    Segments(options, minutes) { value ->
        minutes = value
        store.refreshMinutes = value
        dev.mgwidget.BackgroundRefresh.schedule(ctx)
    }
    if (minutes > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Wake the car each time", Modifier.weight(1f))
            AppSwitch(checked = wake, onCheckedChange = { wake = it; store.refreshWakesCar = it })
        }
        Text(
            if (wake) {
                "Asks the car for live status and battery data. Most up to date, but it wakes the car's modem every time."
            } else {
                "Reads the last status MG's servers hold. Doesn't wake the car, but can lag behind until the car next reports."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Last background refresh: ${store.lastBackgroundRun ?: "not run yet"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BatteryOptimisationRow()
    }
}

/** Android delays background work for apps it is saving battery on; this asks for the exemption. */
@Composable
private fun BatteryOptimisationRow() {
    val ctx = LocalContext.current
    val power = remember { ctx.getSystemService(PowerManager::class.java) }
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(ctx.packageName)) }
    // Re-check after the system dialog closes.
    LifecycleResumeEffect(Unit) {
        exempt = power.isIgnoringBatteryOptimizations(ctx.packageName)
        onPauseOrDispose { }
    }
    if (exempt) {
        Text(
            "Android lets this app refresh in the background.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            "Android may be delaying background refreshes to save the phone's battery.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        AppButton(
            onClick = {
                val ask = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                runCatching { ctx.startActivity(ask) }
                    .onFailure { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Allow background refresh") }
    }
}

/** "Official app for digital key": which app the Digital key buttons open. Defaults to MG i-SMART. */
@Composable
private fun KeyAppSetting() {
    val ctx = LocalContext.current
    val store = remember { dev.mgwidget.Store(ctx) }
    var pkg by remember { mutableStateOf(dev.mgwidget.DigitalKey.packageName(ctx)) }
    var picking by remember { mutableStateOf(false) }
    val label = dev.mgwidget.DigitalKey.appLabel(ctx, pkg)

    Text("Official app for digital key", style = MaterialTheme.typography.bodyMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label ?: "Not installed", style = MaterialTheme.typography.bodyMedium)
            Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { picking = true }) { Text("Change") }
    }
    if (pkg != dev.mgwidget.DigitalKey.DEFAULT_PACKAGE) {
        TextButton(onClick = { store.keyAppPackage = null; pkg = dev.mgwidget.DigitalKey.DEFAULT_PACKAGE }) {
            Text("Use MG i-SMART (default)")
        }
    }

    if (picking) {
        val apps = remember { dev.mgwidget.DigitalKey.launcherApps(ctx) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("App to open for the digital key") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps.size) { i ->
                        val (name, p) = apps[i]
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    store.keyAppPackage = p
                                    pkg = p
                                    picking = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = p == pkg, onClick = null)
                            androidx.compose.foundation.layout.Column {
                                Text(name, style = MaterialTheme.typography.bodyMedium)
                                Text(p, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Close") } },
        )
    }
}
