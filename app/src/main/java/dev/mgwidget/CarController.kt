package dev.mgwidget

import android.content.Context
import org.json.JSONObject

/** Wraps SaicClient with stored credentials and automatic re-login. Blocking. */
class CarController(context: Context) {
    private val store = Store(context)

    fun setLocked(lock: Boolean): Int? = authed { it.setLocked(requireVin(), lock) }

    fun lockStatus(): Int? = authed { it.lockStatus(requireVin()) }

    fun vehicleStatus(): JSONObject? = authed { it.vehicleStatus(requireVin()) }

    fun vehicleStatusCached(): JSONObject? = authed { it.vehicleStatusCached(requireVin()) }

    fun chargingMgmtData(): JSONObject? = authed { it.chargingMgmtData(requireVin()) }

    fun chargingStatus(): JSONObject? = authed { it.chargingStatus(requireVin()) }

    fun vehicleListRaw(): JSONObject? = authed { it.vehicleListRaw() }

    /**
     * Sends one of the remote commands in [CommandCatalog] and returns the raw reply data.
     * [arg] is the temperature (°C), seat level (0-3) or target charge (%) where the command takes one.
     */
    fun execute(key: String, arg: Int? = null): JSONObject? = authed { c ->
        val vin = requireVin()
        val C = CommandCatalog
        when (key) {
            C.tailgateOpen.key -> c.unlockLock(vin, 2)
            C.tailgatePowerOpen.key -> c.powerTailgate(vin, 1)
            C.tailgatePowerClose.key -> c.powerTailgate(vin, 2)
            C.findCar.key -> c.findMyCar(vin, stop = false, horn = true, lights = true)
            C.findCarLights.key -> c.findMyCar(vin, stop = false, horn = false, lights = true)
            C.findCarStop.key -> c.findMyCar(vin, stop = true, horn = false, lights = false)
            C.windowsOpen.key -> c.windows(vin, open = true, sunroof = false, doors = true)
            C.windowsOpenAlt.key -> c.doorWindows(vin, 2)
            C.windowsVent.key -> c.doorWindows(vin, 1)
            C.windowsClose.key -> c.windows(vin, open = false, sunroof = false, doors = true)
            C.sunroofOpen.key -> c.windows(vin, open = true, sunroof = true, doors = false)
            C.sunroofClose.key -> c.windows(vin, open = false, sunroof = true, doors = false)
            C.climateStart.key -> when (store.climateScheme) {
                ClimateScheme.STANDARD -> c.climate(vin, fanSpeed = store.airflow, acOn = null, temperatureIdx = climateTempIdx(arg ?: 21))
                ClimateScheme.IM -> c.climate(vin, fanSpeed = 2, acOn = true, temperatureIdx = climateTempIdx(arg ?: 21))
            }
            C.climateStop.key -> c.climate(vin, fanSpeed = 0, acOn = false, temperatureIdx = 0)
            C.climateFan.key -> when (store.climateScheme) {
                ClimateScheme.STANDARD -> c.climate(vin, fanSpeed = 1, acOn = false, temperatureIdx = 0)
                ClimateScheme.IM -> c.climate(vin, fanSpeed = 1, acOn = true, temperatureIdx = climateTempIdx(arg ?: 21))
            }
            C.defrostFront.key -> c.climate(vin, fanSpeed = 5, acOn = true, temperatureIdx = 8)
            C.defrostRearOn.key -> c.rearWindowHeat(vin, true)
            C.defrostRearOff.key -> c.rearWindowHeat(vin, false)
            C.seatLeft.key -> c.heatedSeat(vin, 17, arg ?: 0)
            C.seatRight.key -> c.heatedSeat(vin, 18, arg ?: 0)
            C.seatRearLeft.key -> c.heatedSeat(vin, 25, arg ?: 0)
            C.seatRearRight.key -> c.heatedSeat(vin, 26, arg ?: 0)
            C.ventLeft.key -> c.ventilatedSeat(vin, 27, arg ?: 0)
            C.ventRight.key -> c.ventilatedSeat(vin, 28, arg ?: 0)
            C.wheelOn.key -> c.heatedSteeringWheel(vin, true)
            C.wheelOff.key -> c.heatedSteeringWheel(vin, false)
            C.chargeStart.key -> c.chargingControl(vin, chrgCtrlReq = 1, portLockReq = 0)
            C.chargeStop.key -> c.chargingControl(vin, chrgCtrlReq = 2, portLockReq = 0)
            C.targetSoc.key -> c.chargingSetting(vin, targetSocCode(arg ?: 80))
            C.scheduleSet.key -> unpackSchedule(arg ?: 0).let { (mode, st, sp) ->
                c.chargingSchedule(vin, st / 60, st % 60, sp / 60, sp % 60, mode)
            }
            C.scheduleOff.key -> {
                // Keep the car's current times; only the mode changes.
                val ch = store.snapshot().charging
                val st = ch?.scheduleStartMinutes ?: 0
                val sp = ch?.scheduleEndMinutes ?: 0
                c.chargingSchedule(vin, st / 60, st % 60, sp / 60, sp % 60, ScheduleMode.OFF)
            }
            C.portUnlock.key -> c.chargingControl(vin, chrgCtrlReq = 0, portLockReq = 2)
            C.portLock.key -> c.chargingControl(vin, chrgCtrlReq = 0, portLockReq = 1)
            C.batteryHeatOn.key -> c.batteryHeating(vin, true)
            C.batteryHeatOff.key -> c.batteryHeating(vin, false)
            else -> throw IllegalArgumentException("Unknown command $key")
        }
    }

    private fun requireVin() = store.vin ?: throw SaicApiException("No car selected. Open the app to set up.", -1)

    private fun <T> authed(block: (SaicClient) -> T): T {
        val client = SaicClient(Regions.byKey(store.regionKey), store.token.orEmpty())
        if (client.token.isEmpty() || System.currentTimeMillis() > store.tokenExpiry - 60_000) relogin(client)
        return try {
            block(client)
        } catch (e: SaicAuthException) {
            relogin(client)
            block(client)
        }
    }

    private fun relogin(client: SaicClient) {
        val email = store.email
        val password = store.password
        if (email.isNullOrEmpty() || password.isNullOrEmpty()) {
            throw SaicAuthException("Not signed in. Open the app to sign in.", -1)
        }
        val result = client.login(email, password)
        store.token = result.token
        store.tokenExpiry = result.expiresAtMillis
    }
}
