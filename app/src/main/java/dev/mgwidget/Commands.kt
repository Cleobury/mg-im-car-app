package dev.mgwidget

/** How far a remote command can be trusted on the IM6. */
enum class Availability(val label: String) {
    /** Tried on an IM6 and worked. */
    VERIFIED("Verified on IM6"),

    /** In the API client, but not yet confirmed on the IM6. */
    EXPERIMENTAL("Experimental"),

    /** Tried on the IM6 and the car didn't act on it. The button stays so it can be re-tested. */
    NOT_SUPPORTED("Not supported on IM6 (timed out)"),

    /** Known from the community clients but not in the API client, so the app never sends it. */
    NOT_IN_CLIENT("Not available yet"),
}

/**
 * One remote action. [opensCar] = it opens something (tailgate, windows, charge port), so the
 * app asks for confirmation first. [defaultArg] is what the Diagnostics test sends for commands
 * that take a value (temperature °C, seat level, target %).
 */
data class CommandInfo(
    val key: String,
    val label: String,
    val availability: Availability,
    val note: String,
    val opensCar: Boolean = false,
    val defaultArg: Int? = null,
)

/** Every remote action the app knows about. Formats from saic-python-client-ng. */
object CommandCatalog {
    private val V = Availability.VERIFIED // confirmed on a UK IM6, December 2026
    private val X = Availability.EXPERIMENTAL

    val lock = CommandInfo("lock", "Lock", Availability.VERIFIED, "vehicle/control rvcReqType 1")
    val unlock = CommandInfo("unlock", "Unlock", Availability.VERIFIED, "vehicle/control rvcReqType 2, lock id 3 (doors)")
    val lockState = CommandInfo(
        "lockState", "Read lock state", Availability.VERIFIED,
        "Reads vehicle/status. lockStatus 1 = locked, confirmed on the IM6.",
    )

    // Tailgate
    val tailgateOpen = CommandInfo(
        "tailgateOpen", "Unlock boot", X,
        "rvcReqType 2, lock id 2 (\"Unlock Tailgate\" in the iSmart app). Accepted on the IM6; the powered tailgate doesn't lift.",
        opensCar = true,
    )
    val tailgatePowerOpen = CommandInfo(
        "tailgatePowerOpen", "Power tailgate: open", Availability.NOT_SUPPORTED,
        "rvcReqType 9, param 31 = 1 (MG S6 EV traffic). On the IM6: code 4 after 59 s, while the car was awake.",
        opensCar = true,
    )
    val tailgatePowerClose = CommandInfo(
        "tailgatePowerClose", "Power tailgate: close", Availability.NOT_SUPPORTED,
        "rvcReqType 9, param 31 = 2 (MG S6 EV traffic). Same command type as power open, which the IM6 ignored.",
    )

    // Find my car
    val findCar = CommandInfo("findCar", "Find my car (horn and lights)", V, "rvcReqType 0, params 1/2/3 = 1")
    val findCarLights = CommandInfo("findCarLights", "Find my car (lights only)", V, "rvcReqType 0, horn param 0")
    val findCarStop = CommandInfo("findCarStop", "Stop find my car", V, "rvcReqType 0, params all 0")

    // Windows
    val windowsOpen = CommandInfo("windowsOpen", "Open all windows", X, "rvcReqType 3, doors 9-12, param 13 = 3", opensCar = true)
    val windowsOpenAlt = CommandInfo("windowsOpenAlt", "Open all windows (S6 value)", X, "rvcReqType 3, param 13 = 2 (MG S6 EV value)", opensCar = true)
    val windowsVent = CommandInfo("windowsVent", "Ventilate windows", V, "rvcReqType 3, param 13 = 1 (MG S6 EV value)", opensCar = true)
    val windowsClose = CommandInfo("windowsClose", "Close all windows", V, "rvcReqType 3, doors 9-12, param 13 = 0")
    val sunroofOpen = CommandInfo("sunroofOpen", "Open sunroof", X, "rvcReqType 3, param 8 = 1, param 13 = 3", opensCar = true)
    val sunroofClose = CommandInfo("sunroofClose", "Close sunroof", X, "rvcReqType 3, param 8 = 1, param 13 = 0")

    // Climate
    val climateStart = CommandInfo(
        "climateStart", "Start A/C", V,
        "rvcReqType 6, param 19 = airflow (standard) or mode 2 with A/C on (IM scheme), param 20 = temperature index",
        defaultArg = 21,
    )
    val climateStop = CommandInfo("climateStop", "Stop A/C", V, "rvcReqType 6, param 19 = 0, A/C off")
    val climateFan = CommandInfo("climateFan", "Ventilation (fan only)", V, "rvcReqType 6, param 19 = 1 (A/C off standard, on with the IM scheme)")
    val defrostFront = CommandInfo("defrostFront", "Front windscreen defrost", V, "rvcReqType 6, param 19 = 5, A/C on, 22 °C")
    val defrostRearOn = CommandInfo("defrostRearOn", "Rear window heater on", X, "rvcReqType 32, param 23 = 1")
    val defrostRearOff = CommandInfo("defrostRearOff", "Rear window heater off", X, "rvcReqType 32, param 23 = 0")
    val seatRight = CommandInfo("seatRight", "Heated seat: front right (driver in UK)", V, "rvcReqType 5, param 18 = level 0-3", defaultArg = 1)
    val seatLeft = CommandInfo("seatLeft", "Heated seat: front left (passenger in UK)", V, "rvcReqType 5, param 17 = level 0-3", defaultArg = 1)
    val seatRearRight = CommandInfo("seatRearRight", "Heated seat: rear right", V, "rvcReqType 5, param 26 = 3 on / 0 off (confirmed on an MG S6 EV)", defaultArg = 3)
    val seatRearLeft = CommandInfo("seatRearLeft", "Heated seat: rear left", V, "rvcReqType 5, param 25 = 3 on / 0 off (confirmed on an MG S6 EV)", defaultArg = 3)
    val ventRight = CommandInfo(
        "ventRight", "Seat ventilation: front right (driver in UK)", V,
        "rvcReqType 22, param 28 = level 0-3. From the library's draft PR (iSmart app analysis).",
        defaultArg = 1,
    )
    val ventLeft = CommandInfo(
        "ventLeft", "Seat ventilation: front left (passenger in UK)", V,
        "rvcReqType 22, param 27 = level 0-3. From the library's draft PR (iSmart app analysis).",
        defaultArg = 1,
    )
    val wheelOn = CommandInfo("wheelOn", "Heated steering wheel on", V, "rvcReqType 8, param 24 = 1")
    val wheelOff = CommandInfo("wheelOff", "Heated steering wheel off", V, "rvcReqType 8, param 24 = 0")

    // Charging
    val chargeStart = CommandInfo("chargeStart", "Start charging", V, "charging/control chrgCtrlReq 1")
    val chargeStop = CommandInfo("chargeStop", "Stop charging", V, "charging/control chrgCtrlReq 2")
    val targetSoc = CommandInfo("targetSoc", "Set target charge level", V, "charging/setting onBdChrgTrgtSOCReq 1-7 (40-100%)", defaultArg = 80)
    val portUnlock = CommandInfo("portUnlock", "Unlock charging cable", X, "charging/control tboxEleccLckCtrlReq 2 (cable lock, not the flap)", opensCar = true)
    val portLock = CommandInfo("portLock", "Lock charging cable", X, "charging/control tboxEleccLckCtrlReq 1 (cable lock, not the flap)")
    val scheduleSet = CommandInfo(
        "scheduleSet", "Set charging schedule", V,
        "charging/reservation: start/end time, tboxReserCtrlReq 1 (between the times) or 3 (until the target). Test sends 00:30-07:30.",
    )
    val scheduleOff = CommandInfo("scheduleOff", "Turn off charging schedule", V, "charging/reservation tboxReserCtrlReq 2")
    val batteryHeatOn = CommandInfo("batteryHeatOn", "Battery heating on", X, "charging/ptcHeat ptcHeatReq 1")
    val batteryHeatOff = CommandInfo("batteryHeatOff", "Battery heating off", X, "charging/ptcHeat ptcHeatReq 2")

    val wired = listOf(lock, unlock, lockState)

    /**
     * The commands shown in the app (Controls, Climate, Map, Diagnostics): only what the official
     * iSmart app offers on the IM6 (checked November 2026).
     */
    val offeredGroups: List<Pair<String, List<CommandInfo>>> = listOf(
        "Find my car" to listOf(findCar, findCarLights, findCarStop),
        "Climate and ventilation" to listOf(climateStart, climateStop, climateFan, defrostFront, windowsVent, windowsClose),
        "Seats and steering wheel" to listOf(seatRight, seatLeft, seatRearRight, seatRearLeft, ventRight, ventLeft, wheelOn, wheelOff),
        "Charging" to listOf(chargeStart, chargeStop, targetSoc, scheduleSet, scheduleOff),
    )

    /**
     * Implemented in the API client but kept off screen since 0.5, because the official iSmart app
     * doesn't offer them on the IM6. Add them back to [offeredGroups] and a screen to use them.
     */
    val hidden: List<CommandInfo> = listOf(
        windowsOpen, windowsOpenAlt, sunroofOpen, sunroofClose,
        defrostRearOn, defrostRearOff,
        portUnlock, portLock, batteryHeatOn, batteryHeatOff,
        tailgateOpen, tailgatePowerOpen, tailgatePowerClose,
    )

    val offered = offeredGroups.flatMap { it.second }
}

/** Schedule modes for charging/reservation (ScheduledChargingMode in the library). */
object ScheduleMode {
    const val BETWEEN_TIMES = 1
    const val OFF = 2
    const val UNTIL_TARGET = 3
}

/** Packs a schedule into the one Int a command takes: mode, start and end as minutes after midnight. */
fun scheduleArg(mode: Int, startMinutes: Int, endMinutes: Int): Int = mode * 100_000_000 + startMinutes * 10_000 + endMinutes

/** Unpacks [scheduleArg]: (mode, startMinutes, endMinutes). 0 means the Diagnostics default, 00:30-07:30. */
fun unpackSchedule(arg: Int): Triple<Int, Int, Int> =
    if (arg <= 0) Triple(ScheduleMode.BETWEEN_TIMES, 30, 450)
    else Triple(arg / 100_000_000, (arg / 10_000) % 10_000, arg % 10_000)

/** SOC percentage (40-100, steps of 10) to the code charging/setting expects (1 = 40% ... 7 = 100%). */
fun targetSocCode(percent: Int): Int = ((percent.coerceIn(40, 100) - 40) / 10) + 1

/**
 * Cabin temperature (°C) to the index climate control expects: 2 + t - 16, the community
 * mapping for most MG models (16-28 °C).
 */
fun climateTempIdx(celsius: Int): Int = 2 + celsius.coerceIn(16, 28) - 16

/**
 * How climate commands are built. STANDARD: param 19 is the airflow (fan speed), as in
 * saic-python-client-ng. IM: param 19 is a mode (1 fan only, 2 A/C at the set temperature,
 * 5 defrost) with A/C on, as the Home Assistant mg_saic integration does for the MG IM5 (P12L).
 */
enum class ClimateScheme(val label: String) { STANDARD("Standard"), IM("IM") }
