package dev.mgwidget

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Odometer, displayed range and battery % the car reported together, at one moment. Distances in km. */
data class Reading(val timeMillis: Long, val odometerKm: Double, val rangeKm: Double?, val socPercent: Int?) {

    fun sameValues(o: Reading) = odometerKm == o.odometerKm && rangeKm == o.rangeKm && socPercent == o.socPercent

    fun toLine() = "$timeMillis,$odometerKm,${rangeKm ?: ""},${socPercent ?: ""}"

    companion object {
        fun parse(line: String): Reading? {
            val p = line.split(",")
            if (p.size != 4) return null
            return Reading(p[0].toLongOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull(), p[3].toIntOrNull())
        }

        /**
         * From replies received in the same fetch. Never pass a saved or merged reply: pairing an old
         * odometer with a new battery % would corrupt the efficiency sums. Null without an odometer.
         */
        fun from(status: JSONObject?, charge: JSONObject?, nowMillis: Long): Reading? {
            val s = CarSnapshot.from(status, charge, preferStatus = true)
            val odometer = s.mileageKm ?: return null
            if (s.rangeKm == null && s.socPercent == null) return null
            return Reading(s.statusTimeMillis ?: nowMillis, odometer, s.rangeKm, s.socPercent)
        }

        /** Whether [next] adds anything: not a repeat, not older than [last], and the odometer can't go back. */
        fun isNew(last: Reading?, next: Reading) =
            last == null || (next.timeMillis > last.timeMillis && next.odometerKm >= last.odometerKm && !next.sameValues(last))
    }
}

/** The log of [Reading]s: one CSV line per change, one file per car, in the app's private storage. */
object History {
    private const val PREFIX = "history-"
    private var loadedFor: String? = null
    private var cache: List<Reading> = emptyList()

    private fun file(context: Context, vin: String) = File(context.filesDir, "$PREFIX$vin.csv")

    /** Reads a file the first time: call off the main thread. */
    @Synchronized
    fun load(context: Context): List<Reading> {
        val vin = Store(context).vin ?: return emptyList()
        if (loadedFor != vin) {
            val f = file(context, vin)
            cache = if (f.exists()) f.readLines().mapNotNull { Reading.parse(it) } else emptyList()
            loadedFor = vin
        }
        return cache
    }

    /** Appends a reading if anything changed. */
    @Synchronized
    fun record(context: Context, status: JSONObject?, charge: JSONObject?) {
        val vin = Store(context).vin ?: return
        val next = Reading.from(status, charge, System.currentTimeMillis()) ?: return
        val all = load(context)
        if (!Reading.isNew(all.lastOrNull(), next)) return
        file(context, vin).appendText(next.toLine() + "\n")
        cache = all + next
    }

    @Synchronized
    fun clear(context: Context) {
        context.filesDir.listFiles { f -> f.name.startsWith(PREFIX) }?.forEach { it.delete() }
        loadedFor = null
        cache = emptyList()
    }
}

/** What was driven and used over some stretch without charging, or the total of several. */
data class Usage(val distanceKm: Double = 0.0, val socUsed: Int = 0, val rangeUsedKm: Double = 0.0, val endMillis: Long = 0) {

    operator fun plus(o: Usage) =
        Usage(distanceKm + o.distanceKm, socUsed + o.socUsed, rangeUsedKm + o.rangeUsedKm, maxOf(endMillis, o.endMillis))

    /** Battery % comes in whole numbers, so a short drive says little: null until enough has been used. */
    fun kmPerKwh(batteryKwh: Double): Double? =
        if (socUsed >= MIN_SOC_USED && distanceKm > 0) distanceKm / (socUsed / 100.0 * batteryKwh) else null

    /** Distance driven as a share of the displayed range it took: 100 = the range display was spot on. */
    val rangeAccuracyPercent: Int?
        get() = if (socUsed >= MIN_SOC_USED && distanceKm > 0 && rangeUsedKm > 0) Math.round(distanceKm / rangeUsedKm * 100).toInt() else null

    companion object {
        const val MIN_SOC_USED = 5
    }
}

object Efficiency {
    private const val PARKED_KM = 0.2

    /** More km than this per 1% of battery isn't believable: the car must have charged between two readings. */
    private const val MAX_KM_PER_PERCENT = 12.0

    /**
     * Splits the log at each charge and returns the use in each stretch, oldest first; the last one is
     * "since the last charge". Battery used while parked counts. A 1% rise isn't taken as a charge, as
     * regenerative braking and rounding cause those.
     */
    fun stretches(readings: List<Reading>): List<Usage> {
        val out = mutableListOf<Usage>()
        var start: Reading? = null
        var low: Reading? = null // most recent reading at the stretch's lowest battery %
        var last: Reading? = null
        fun close(end: Reading) {
            val s = start ?: return
            out += Usage(
                end.odometerKm - s.odometerKm,
                s.socPercent!! - end.socPercent!!,
                if (s.rangeKm != null && end.rangeKm != null) s.rangeKm - end.rangeKm else 0.0,
                end.timeMillis,
            )
        }
        for (r in readings) {
            val soc = r.socPercent ?: continue
            val s = start
            val l = low
            val p = last
            if (s == null || l == null || p == null) {
                start = r; low = r
            } else if (soc >= l.socPercent!! + 2) {
                close(l)
                start = r; low = r
            } else if (r.odometerKm - p.odometerKm > (maxOf(p.socPercent!! - soc, 0) + 2) * MAX_KM_PER_PERCENT) {
                close(p)
                start = r; low = r
            } else if (soc > s.socPercent!! && r.odometerKm - s.odometerKm < PARKED_KM) {
                start = r; low = r // still charging: the stretch starts from the fullest point
            } else if (soc <= l.socPercent) {
                low = r
            }
            last = r
        }
        last?.let { close(it) }
        return out
    }

    fun total(readings: List<Reading>): Usage =
        stretches(readings).filter { it.distanceKm > 0 }.fold(Usage()) { a, b -> a + b }

    fun lastDays(readings: List<Reading>, days: Long, nowMillis: Long): Usage =
        total(readings.filter { it.timeMillis >= nowMillis - TimeUnit.DAYS.toMillis(days) })
}

object Registration {
    private val current = Regex("([A-Z]{2}[0-9]{2})([A-Z]{3})")

    /** Capitals and single spaces; a current-style UK plate gets its space (AB12CDE to AB12 CDE). */
    fun tidy(input: String): String? {
        val t = input.trim().uppercase(java.util.Locale.UK).replace(Regex("\\s+"), " ")
        val m = current.matchEntire(t.replace(" ", ""))
        return (if (m != null) "${m.groupValues[1]} ${m.groupValues[2]}" else t).ifEmpty { null }
    }
}
