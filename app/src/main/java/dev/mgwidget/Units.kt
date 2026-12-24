package dev.mgwidget

/** Distances are stored in km (as the car reports them) and converted only for display. */
object Units {
    const val KM_PER_MILE = 1.609344

    /** "194 mi" or "312 km". [grouping] adds thousands separators (for the odometer). */
    fun distance(km: Double, miles: Boolean, grouping: Boolean = true): String {
        val v = if (miles) km / KM_PER_MILE else km
        val unit = if (miles) "mi" else "km"
        return (if (grouping) "%,.0f $unit" else "%.0f $unit").format(v)
    }

    /** "3.2 mi/kWh" or "5.1 km/kWh". */
    fun efficiency(kmPerKwh: Double, miles: Boolean): String =
        if (miles) "%.1f mi/kWh".format(kmPerKwh / KM_PER_MILE) else "%.1f km/kWh".format(kmPerKwh)

    /** Tyre pressure: psi with miles, bar with kilometres. */
    fun pressure(kpa: Int, miles: Boolean): String =
        if (miles) "%.0f psi".format(kpa * 0.1450377) else "%.1f bar".format(kpa / 100.0)

    /** Speed from km/h, in mph or km/h. */
    fun speed(kmh: Double, miles: Boolean): String =
        if (miles) "%.0f mph".format(kmh / KM_PER_MILE) else "%.0f km/h".format(kmh)
}
