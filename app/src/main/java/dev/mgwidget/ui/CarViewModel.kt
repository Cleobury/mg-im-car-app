package dev.mgwidget.ui

import android.app.Application
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.mgwidget.ACTION_LOCK
import dev.mgwidget.ACTION_REFRESH
import dev.mgwidget.ACTION_UNLOCK
import dev.mgwidget.CarCommands
import dev.mgwidget.CarController
import dev.mgwidget.CarRepository
import dev.mgwidget.CarSnapshot
import dev.mgwidget.CommandCatalog
import dev.mgwidget.History
import dev.mgwidget.Reading
import dev.mgwidget.Registration
import dev.mgwidget.SaicApiException
import dev.mgwidget.Store
import dev.mgwidget.WidgetRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One Diagnostics fetch or command test. Never holds credentials. */
data class DiagResult(
    val ok: Boolean,
    val summary: String,
    val body: String?,
    val elapsedMs: Long,
    val atMillis: Long = System.currentTimeMillis(),
)

class CarViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val repo = CarRepository(app)
    private val controller = CarController(app)

    var configured by mutableStateOf(store.isConfigured); private set
    var vehicleName by mutableStateOf(store.vehicleName ?: "My MG"); private set
    var snapshot by mutableStateOf(store.snapshot()); private set
    var registration by mutableStateOf(store.registration); private set
    var batteryKwh by mutableStateOf(store.batteryKwh); private set

    /** Logged mileage, range and battery changes, oldest first. */
    var history by mutableStateOf<List<Reading>>(emptyList()); private set
    var lastFetch by mutableStateOf(store.lastFetchMillis); private set
    var refreshing by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    var commandRunning by mutableStateOf(false); private set
    var commandStatus by mutableStateOf(store.statusText); private set
    var commandStatusTime by mutableStateOf(store.statusTime); private set

    var themeMode by mutableStateOf(store.darkTheme); private set

    /** Diagnostics: endpoint key -> last result. */
    val diag = mutableStateMapOf<String, DiagResult>()
    val diagRunning = mutableStateMapOf<String, Boolean>()

    /** Shows background and widget refreshes on an open screen as soon as they are saved. */
    private val storeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reloadFromStore() }

    init {
        store.observe(storeListener)
        viewModelScope.launch {
            WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(CarCommands.WORK_NAME).collect { infos ->
                commandRunning = infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
                reloadFromStore()
            }
        }
    }

    override fun onCleared() = store.stopObserving(storeListener)

    private var autoRefreshStopped = false

    /**
     * Runs while the app is on screen: reads SAIC's saved status (no wake) on opening and then every
     * [OPEN_REFRESH_MS], so nothing needs pulling down. Skipped if something else fetched just before.
     */
    suspend fun keepFresh() {
        autoRefreshStopped = false
        while (true) {
            reloadFromStore()
            val age = System.currentTimeMillis() - store.lastFetchMillis
            if (age !in 0 until RECENT_MS && !autoRefreshStopped) refresh(live = false)
            delay(OPEN_REFRESH_MS)
        }
    }

    fun reloadFromStore() {
        configured = store.isConfigured
        vehicleName = store.vehicleName ?: "My MG"
        snapshot = store.snapshot()
        registration = store.registration
        batteryKwh = store.batteryKwh
        viewModelScope.launch {
            history = withContext(Dispatchers.IO) { runCatching { History.load(getApplication()) }.getOrDefault(emptyList()) }
        }
        lastFetch = store.lastFetchMillis
        commandStatus = store.statusText
        commandStatusTime = store.statusTime
    }

    /** [live] = ask the car (wakes it); otherwise read SAIC's cached status. */
    fun refresh(live: Boolean) {
        if (refreshing || !configured) return
        refreshing = true
        error = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { if (live) repo.refreshLive() else repo.refreshCached() }
            }
            result.onFailure {
                error = friendly(it)
                // Keep trying through network blips, but not after a server refusal: repeated failed
                // sign-ins can lock the MG account. Coming back to the app tries again.
                autoRefreshStopped = (it as? SaicApiException)?.code != 500
            }
            reloadFromStore()
            refreshing = false
        }
    }

    fun refreshCharging() {
        if (refreshing || !configured) return
        refreshing = true
        error = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { repo.refreshCharging() } }.onFailure { error = friendly(it) }
            reloadFromStore()
            refreshing = false
        }
    }

    fun lock() = CarCommands.run(getApplication(), ACTION_LOCK).also { reloadFromStore() }
    fun unlock() = CarCommands.run(getApplication(), ACTION_UNLOCK).also { reloadFromStore() }
    fun checkLockState() = CarCommands.run(getApplication(), ACTION_REFRESH).also { reloadFromStore() }

    fun setTheme(mode: String) {
        store.darkTheme = mode
        themeMode = mode
    }

    var confirmUnlock: Boolean
        get() = store.confirmUnlock
        set(v) {
            store.confirmUnlock = v
            WidgetRenderer.updateAll(getApplication())
        }

    fun saveRegistration(text: String) {
        store.registration = Registration.tidy(text)
        registration = store.registration
    }

    fun saveBatteryKwh(kwh: Double) {
        store.batteryKwh = kwh
        batteryKwh = store.batteryKwh
    }

    fun signOut() {
        store.clear()
        History.clear(getApplication())
        WidgetRenderer.updateAll(getApplication())
        diag.clear()
        reloadFromStore()
    }

    // ----------------------------------------------------------------- diagnostics

    fun diagFetch(key: String) {
        if (diagRunning[key] == true) return
        diagRunning[key] = true
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (key) {
                        DIAG_CACHED -> controller.vehicleStatusCached()
                        DIAG_STATUS -> controller.vehicleStatus()?.also {
                            Store(getApplication()).lastStatusJson = it.toString()
                            repo.record(it, null)
                        }
                        DIAG_MGMT -> controller.chargingMgmtData()?.also {
                            Store(getApplication()).lastChargeJson = it.toString()
                            repo.record(null, it)
                        }
                        DIAG_CHARGE_STATUS -> controller.chargingStatus()
                        DIAG_VEHICLES -> controller.vehicleListRaw()
                        else -> null
                    }
                }
            }
            val elapsed = System.currentTimeMillis() - started
            diag[key] = result.fold(
                onSuccess = { DiagResult(true, if (it == null) "OK, no data" else "OK", it?.toString(2), elapsed) },
                onFailure = { DiagResult(false, failText(it), null, elapsed) },
            )
            if (key == DIAG_STATUS || key == DIAG_MGMT) {
                store.lastFetchMillis = System.currentTimeMillis()
                WidgetRenderer.updateAll(getApplication())
            }
            reloadFromStore()
            diagRunning[key] = false
        }
    }

    fun diagFetchAll() = listOf(DIAG_CACHED, DIAG_STATUS, DIAG_MGMT, DIAG_CHARGE_STATUS, DIAG_VEHICLES)
        .forEach { diagFetch(it) }

    // ------------------------------------------------------- remote commands

    fun commandRunning(key: String) = diagRunning["cmd:$key"] == true
    fun commandResult(key: String): DiagResult? = diag["cmd:$key"]

    /**
     * Sends a command straight away (the app must stay open until the car replies).
     * The result, error code and timing are kept under "cmd:<key>", which Diagnostics shows too.
     * On success, SAIC's saved status is re-read (no wake) so the screens catch up.
     */
    /** Last commanded state per control key (see [Store.lastSentJson]). */
    val lastSent = mutableStateMapOf<String, Int>().apply {
        runCatching {
            val o = JSONObject(store.lastSentJson)
            o.keys().forEach { k -> put(k, o.getInt(k)) }
        }
    }

    private fun recordSent(stateKey: String, value: Int) {
        // The climate modes exclude each other: turning one on turns the others off; any "off" stops them all.
        if (stateKey.startsWith("climate.")) {
            CLIMATE_KEYS.forEach { lastSent[it] = 0 }
        }
        // Find my car: horn+lights and lights only share one stop command.
        if (stateKey.startsWith("find.")) {
            listOf("find.horn", "find.lights").forEach { lastSent[it] = 0 }
        }
        lastSent[stateKey] = value
        store.lastSentJson = JSONObject(lastSent.toMap()).toString()
    }

    /**
     * Sends a command and, if it succeeds, records [state] (control key to value) as the last commanded
     * state for controls the car doesn't report.
     */
    fun runCommand(commandKey: String, arg: Int? = null, state: Pair<String, Int>? = null, onDone: ((DiagResult) -> Unit)? = null) {
        val key = "cmd:$commandKey"
        if (diagRunning[key] == true || !configured) return
        diagRunning[key] = true
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) { runCatching { controller.execute(commandKey, arg) } }
            val elapsed = System.currentTimeMillis() - started
            val r = result.fold(
                onSuccess = { data ->
                    DiagResult(true, "Sent · car replied" + (if (arg != null && arg < 1000) " (value $arg)" else ""), data?.toString(2), elapsed)
                },
                onFailure = { DiagResult(false, failText(it), null, elapsed) },
            )
            diag[key] = r
            diagRunning[key] = false
            onDone?.invoke(r)
            if (r.ok) {
                state?.let { (k, v) -> recordSent(k, v) }
                when (commandKey) {
                    CommandCatalog.portLock.key -> store.commandedPortLocked = true
                    CommandCatalog.portUnlock.key -> store.commandedPortLocked = false
                }
                withContext(Dispatchers.IO) { runCatching { repo.refreshCached() } }
                reloadFromStore()
            }
        }
    }

    // --------------------------------------------------------------------- units

    var useMiles by mutableStateOf(store.distanceMiles); private set

    // ------------------------------------------------------------------- climate

    var climateScheme by mutableStateOf(store.climateScheme); private set
    var airflow by mutableStateOf(store.airflow); private set

    fun chooseClimateScheme(scheme: dev.mgwidget.ClimateScheme) {
        store.climateScheme = scheme
        climateScheme = scheme
    }

    var climateTemp by mutableStateOf(store.climateTemp); private set

    fun chooseClimateTemp(celsius: Int) {
        store.climateTemp = celsius
        climateTemp = store.climateTemp
    }

    // The car reports one climate status for all modes: 0 off, 5 defrost, anything else running.
    // A/C and fan only can't be told apart from it, so the last mode sent decides which is on.
    private val fanLast get() = lastSent["climate.fan"] == 1
    val acReported: Boolean? get() = snapshot.remoteClimateStatus?.let { it != 0 && it != 5 && !fanLast }
    val fanReported: Boolean? get() = snapshot.remoteClimateStatus?.let { it != 0 && it != 5 && fanLast }
    val defrostReported: Boolean? get() = snapshot.remoteClimateStatus?.let { it == 5 }

    fun chooseAirflow(level: Int) {
        store.airflow = level
        airflow = store.airflow
    }

    fun setMiles(miles: Boolean) {
        store.distanceMiles = miles
        useMiles = miles
        WidgetRenderer.updateAll(getApplication())
    }

    /** Runs a wired command directly (not through WorkManager) so the result, code and timing show up here. */
    fun diagTest(commandKey: String) {
        val key = "cmd:$commandKey"
        if (diagRunning[key] == true) return
        diagRunning[key] = true
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (commandKey) {
                        "lock" -> controller.setLocked(true)
                        "unlock" -> controller.setLocked(false)
                        "lockState" -> controller.lockStatus()
                        else -> throw IllegalArgumentException("Use runCommand for $commandKey")
                    }
                }
            }
            val elapsed = System.currentTimeMillis() - started
            diag[key] = result.fold(
                onSuccess = { DiagResult(true, "OK · lockStatus reported: ${it ?: "none"}", null, elapsed) },
                onFailure = { DiagResult(false, failText(it), null, elapsed) },
            )
            diagRunning[key] = false
        }
    }

    /** Everything Diagnostics has, as one text block for copy / share. */
    fun diagReport(): String = buildString {
        appendLine("MG Car Keys diagnostics")
        appendLine("Car: $vehicleName")
        appendLine("Region: ${store.regionKey}")
        appendLine()
        diag.toSortedMap().forEach { (k, r) ->
            appendLine("== $k ==")
            appendLine("${r.summary} (${r.elapsedMs} ms)")
            r.body?.let { appendLine(it) }
            appendLine()
        }
        if (diag.isEmpty()) {
            appendLine("== Saved status ==")
            appendLine(prettyOrNone(store.lastStatusJson))
            appendLine("== Saved charging data ==")
            appendLine(prettyOrNone(store.lastChargeJson))
        }
    }

    fun savedStatusJson(): String = prettyOrNone(store.lastStatusJson)
    fun savedChargeJson(): String = prettyOrNone(store.lastChargeJson)

    private fun prettyOrNone(raw: String?): String = raw?.let {
        runCatching { JSONObject(it).toString(2) }.recoverCatching { _ -> JSONArray(it).toString(2) }.getOrDefault(it)
    } ?: "(nothing saved yet)"

    private fun failText(t: Throwable): String = when (t) {
        is SaicApiException -> "Failed: ${t.message} (code ${t.code})"
        else -> "Failed: ${t.javaClass.simpleName}: ${t.message}"
    }

    private fun friendly(t: Throwable): String = when (t) {
        is SaicApiException -> t.message ?: "Request failed"
        else -> "Something went wrong (${t.javaClass.simpleName})"
    }

    companion object {
        private const val OPEN_REFRESH_MS = 60_000L
        private const val RECENT_MS = 30_000L
        val CLIMATE_KEYS = listOf("climate.ac", "climate.fan", "climate.defrost")
        const val DIAG_CACHED = "1 Cached status (no wake)"
        const val DIAG_STATUS = "2 Live vehicle status"
        const val DIAG_MGMT = "3 Battery and charging data"
        const val DIAG_CHARGE_STATUS = "4 Charging status"
        const val DIAG_VEHICLES = "5 Vehicle list"
    }
}

fun CarSnapshot.isEmpty() = statusTimeMillis == null && lockStatus == null && socPercent == null && mileageKm == null
