package dev.mgwidget

import org.json.JSONObject

/**
 * What the car reported, decoded for display. Every field is nullable: the IM6 may not send it.
 *
 * Decoding (units, which value means "open") follows the community clients for MG cars
 * (saic-python-client-ng and saic-python-mqtt-gateway). Checked against a real IM6 status (Nov 2026):
 * mileage and fuelRangeElec are tenths of a km, batteryVoltage tenths of a volt, temperatures whole °C,
 * tyre pressures x 4 kPa, lockStatus 1 = locked, and -128 means "not reported".
 */
data class CarSnapshot(
    val statusTimeMillis: Long? = null,
    val lockStatus: Int? = null,
    val socPercent: Int? = null,
    val rangeKm: Double? = null,
    val mileageKm: Double? = null,
    val doors: Map<String, Int?> = emptyMap(),
    val windows: Map<String, Int?> = emptyMap(),
    val bonnet: Int? = null,
    val boot: Int? = null,
    val sunroof: Int? = null,
    /** Tyre pressures in kPa (raw value x 4, the community scaling; IM6 reports e.g. 63 = 252 kPa). */
    val tyresKpa: Map<String, Int?> = emptyMap(),
    val interiorTempC: Int? = null,
    val exteriorTempC: Int? = null,
    val batteryVoltage: Double? = null,
    val remoteClimateStatus: Int? = null,
    val seatHeat: Map<String, Int?> = emptyMap(),
    val steeringHeatLevel: Int? = null,
    /** Front seat ventilation levels (frontLeft/RightSeatVentLevel). */
    val seatVent: Map<String, Int?> = emptyMap(),
    val powerMode: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsStatus: Int? = null,
    val gpsTimeMillis: Long? = null,
    val charging: ChargeSnapshot? = null,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null && !(latitude == 0.0 && longitude == 0.0)

    companion object {
        /**
         * Merge whatever responses we have. [charge] is the `vehicle/charging/mgmtData` reply.
         * [preferStatus]: the status reply is newer than the charging reply, so its battery % and range
         * win (otherwise a stale charging reply would hide every later status update).
         */
        fun from(status: JSONObject?, charge: JSONObject?, preferStatus: Boolean = false): CarSnapshot {
            val b = status?.optJSONObject("basicVehicleStatus")
            val gps = status?.optJSONObject("gpsPosition")
            val pos = gps?.optJSONObject("wayPoint")?.optJSONObject("position")
            val chargeSnap = charge?.let { ChargeSnapshot.from(it) }

            val socFromStatus = b?.int("extendedData1")?.takeIf { it in 1..100 }
            val rangeFromStatus = b?.int("fuelRangeElec")?.takeIf { it > 0 }?.let { it / 10.0 }
            return CarSnapshot(
                statusTimeMillis = status?.long("statusTime")?.takeIf { it > 0 }?.let { it * 1000 },
                lockStatus = b?.int("lockStatus"),
                socPercent = if (preferStatus) socFromStatus ?: chargeSnap?.socPercent
                else chargeSnap?.socPercent ?: socFromStatus,
                rangeKm = if (preferStatus) rangeFromStatus ?: chargeSnap?.rangeKm
                else chargeSnap?.rangeKm ?: rangeFromStatus,
                mileageKm = b?.int("mileage")?.takeIf { it > 0 }?.let { it / 10.0 }
                    ?: chargeSnap?.mileageKm,
                doors = linkedMapOf(
                    "Driver" to b?.int("driverDoor"),
                    "Passenger" to b?.int("passengerDoor"),
                    "Rear left" to b?.int("rearLeftDoor"),
                    "Rear right" to b?.int("rearRightDoor"),
                ),
                windows = linkedMapOf(
                    "Driver" to b?.int("driverWindow"),
                    "Passenger" to b?.int("passengerWindow"),
                    "Rear left" to b?.int("rearLeftWindow"),
                    "Rear right" to b?.int("rearRightWindow"),
                ),
                bonnet = b?.int("bonnetStatus"),
                boot = b?.int("bootStatus"),
                sunroof = b?.int("sunroofStatus"),
                tyresKpa = linkedMapOf(
                    "Front left" to b?.int("frontLeftTyrePressure")?.toKpa(),
                    "Front right" to b?.int("frontRightTyrePressure")?.toKpa(),
                    "Rear left" to b?.int("rearLeftTyrePressure")?.toKpa(),
                    "Rear right" to b?.int("rearRightTyrePressure")?.toKpa(),
                ),
                interiorTempC = b?.int("interiorTemperature")?.takeIf { it in -60..90 },
                exteriorTempC = b?.int("exteriorTemperature")?.takeIf { it in -60..90 },
                batteryVoltage = b?.int("batteryVoltage")?.takeIf { it > 0 }?.let { it / 10.0 },
                remoteClimateStatus = b?.int("remoteClimateStatus"),
                seatHeat = linkedMapOf(
                    "Front left" to b?.int("frontLeftSeatHeatLevel"),
                    "Front right" to b?.int("frontRightSeatHeatLevel"),
                    "Rear left" to b?.int("secondRowLeftSeatHeatLevel"),
                    "Rear right" to b?.int("secondRowRightSeatHeatLevel"),
                ),
                steeringHeatLevel = b?.int("steeringHeatLevel"),
                seatVent = linkedMapOf(
                    "Front left" to b?.int("frontLeftSeatVentLevel"),
                    "Front right" to b?.int("frontRightSeatVentLevel"),
                ),
                powerMode = b?.int("powerMode"),
                latitude = pos?.int("latitude")?.let { it / 1_000_000.0 },
                longitude = pos?.int("longitude")?.let { it / 1_000_000.0 },
                gpsStatus = gps?.int("gpsStatus"),
                gpsTimeMillis = gps?.long("timeStamp")?.takeIf { it > 0 }?.let { it * 1000 },
                charging = chargeSnap,
            )
        }

        private fun Int.toKpa(): Int? = if (this <= 0) null else this * 4
    }
}

data class ChargeSnapshot(
    val socPercent: Int? = null,
    val chargingStatusCode: Int? = null,
    val isCharging: Boolean = false,
    val pluggedIn: Boolean? = null,
    val remainingMinutes: Int? = null,
    val powerKw: Double? = null,
    val voltage: Double? = null,
    val currentA: Double? = null,
    val targetSocPercent: Int? = null,
    /** Remaining range as the car displays it (see [displayedRangeKm]). */
    val rangeKm: Double? = null,
    val mileageKm: Double? = null,
    val chargePortLocked: Boolean? = null,
    val batteryHeating: Boolean? = null,
    /** bmsReserCtrlDspCmd: 1 between the times, 2 off, 3 until the target (library ScheduledChargingMode). */
    val scheduleMode: Int? = null,
    val scheduleStartMinutes: Int? = null,
    val scheduleEndMinutes: Int? = null,
) {
    companion object {
        private val targetCodes = mapOf(1 to 40, 2 to 50, 3 to 60, 4 to 70, 5 to 80, 6 to 90, 7 to 100)

        /**
         * Remaining range from the charging reply: `fuelRangeElec` (tenths of a km), else the instrument
         * cluster's whole-km figure. Not `bmsEstdElecRng`: that is the battery system's own estimate and
         * reads higher than what the car shows (358 against 330 km in the community client's sample).
         */
        private fun displayedRangeKm(mgmt: JSONObject?, rvs: JSONObject?): Double? =
            rvs?.int("fuelRangeElec")?.takeIf { it > 0 }?.let { it / 10.0 }
                ?: mgmt?.int("clstrElecRngToEPT")?.takeIf { it in 1..2045 }?.toDouble()

        fun from(data: JSONObject): ChargeSnapshot {
            val m = data.optJSONObject("chrgMgmtData")
            val r = data.optJSONObject("rvsChargeStatus")
            val sts = m?.int("bmsChrgSts")
            val voltage = m?.int("bmsPackVol")?.let { it * 0.25 }
            val current = m?.int("bmsPackCrnt")?.let { it * 0.05 - 1000.0 }
            val onboard = m?.int("ccuOnbdChrgrPlugOn")
            val offboard = m?.int("ccuOffBdChrgrPlugOn")
            val gun = r?.int("chargingGunState")
            return ChargeSnapshot(
                socPercent = m?.int("bmsPackSOCDsp")?.let { (it / 10.0).toInt() }?.takeIf { it in 0..100 },
                chargingStatusCode = sts,
                isCharging = sts != null && sts in setOf(1, 3, 10, 12),
                pluggedIn = when {
                    onboard == null && offboard == null && gun == null -> null
                    else -> onboard == 1 || offboard == 1 || gun == 1
                },
                remainingMinutes = m?.int("chrgngRmnngTime")?.takeIf { it in 1..6000 },
                powerKw = if (voltage != null && current != null) voltage * current / 1000.0 else null,
                voltage = voltage,
                currentA = current,
                targetSocPercent = targetCodes[m?.int("bmsOnBdChrgTrgtSOCDspCmd")],
                rangeKm = displayedRangeKm(m, r),
                mileageKm = r?.int("mileage")?.takeIf { it > 0 }?.let { it / 10.0 },
                // 1 = locked (library). 2 is taken as unlocked; 0 and anything else as "not reported".
                chargePortLocked = when (m?.int("ccuEleccLckCtrlDspCmd")) { 1 -> true; 2 -> false; else -> null },
                batteryHeating = m?.int("bmsPTCHeatReqDspCmd")?.let { it == 1 },
                scheduleMode = m?.int("bmsReserCtrlDspCmd"),
                scheduleStartMinutes = minutes(m?.int("bmsReserStHourDspCmd"), m?.int("bmsReserStMintueDspCmd")),
                scheduleEndMinutes = minutes(m?.int("bmsReserSpHourDspCmd"), m?.int("bmsReserSpMintueDspCmd")),
            )
        }
    }
}

/** SAIC sends -128 for a value the car doesn't report (e.g. elecRangeStdA, rear OS tyre pressures). */
private const val NOT_REPORTED = -128

private fun minutes(h: Int?, m: Int?): Int? =
    if (h != null && m != null && h in 0..23 && m in 0..59) h * 60 + m else null

internal fun JSONObject.int(name: String): Int? =
    if (has(name) && !isNull(name)) optInt(name).takeIf { it != NOT_REPORTED } else null
internal fun JSONObject.long(name: String): Long? = if (has(name) && !isNull(name)) optLong(name) else null

/** "Open" / "Closed" for the community 0/1 convention; other codes shown as-is. */
fun openClosed(code: Int?): String = when (code) {
    null -> "—"
    0 -> "Closed"
    1 -> "Open"
    else -> "Code $code"
}

fun lockText(code: Int?): String = when (code) {
    null -> "Unknown"
    1 -> "Locked"
    0 -> "Unlocked"
    else -> "Code $code"
}
