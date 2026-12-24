package dev.mgwidget

import android.content.Context
import org.json.JSONObject

/**
 * Fetches data from the car and keeps the last replies in [Store]. Blocking: call off the main thread.
 * Used by the app screens and by the widget's background worker.
 */
class CarRepository(private val context: Context) {
    private val store = Store(context)
    private val controller = CarController(context)

    /** Last status SAIC stored. Doesn't wake the car. Merged over the previous full status. */
    fun refreshCached(): CarSnapshot {
        val cached = controller.vehicleStatusCached()
        if (cached != null) {
            record(cached, null)
            val previous = store.lastStatusJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
            store.lastStatusJson = mergeCached(previous, cached).toString()
        }
        return saved()
    }

    /** Live status plus battery data. Wakes the car. Charging data failing doesn't fail the whole refresh. */
    fun refreshLive(): CarSnapshot {
        val status = controller.vehicleStatus()
        status?.let { store.lastStatusJson = it.toString() }
        val charge = runCatching { controller.chargingMgmtData() }.getOrNull()
        charge?.let { store.lastChargeJson = it.toString() }
        record(status, charge)
        return saved()
    }

    /** Live status only (what the widget's status tap uses). Wakes the car. */
    fun refreshStatusOnly(): CarSnapshot {
        controller.vehicleStatus()?.let { store.lastStatusJson = it.toString(); record(it, null) }
        return saved()
    }

    fun refreshCharging(): CarSnapshot {
        controller.chargingMgmtData()?.let { store.lastChargeJson = it.toString(); record(null, it) }
        return saved()
    }

    /** After a confirmed lock/unlock, store the resulting lock state so screens and the widget agree. */
    fun recordLockResult(lockStatus: Int) {
        val status = store.lastStatusJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        val basic = status.optJSONObject("basicVehicleStatus") ?: JSONObject().also { status.put("basicVehicleStatus", it) }
        basic.put("lockStatus", lockStatus)
        status.put(LOCK_SET_AT, System.currentTimeMillis() / 1000)
        store.lastStatusJson = status.toString()
    }

    /** Logs mileage, range and battery % from fresh replies. A storage problem mustn't fail the refresh. */
    fun record(status: JSONObject?, charge: JSONObject?) {
        runCatching { History.record(context, status, charge) }
    }

    private fun saved(): CarSnapshot {
        store.lastFetchMillis = System.currentTimeMillis()
        WidgetRenderer.updateAll(context)
        return store.snapshot()
    }

    companion object {
        /** When the app itself last locked or unlocked, in seconds like SAIC's `statusTime`. */
        private const val LOCK_SET_AT = "appLockSetAt"

        /**
         * SAIC's saved status can be older than a live reading we already have. Only take it if it isn't,
         * and never let a report from before our own lock or unlock undo that result.
         */
        fun mergeCached(previous: JSONObject, cached: JSONObject): JSONObject {
            val at = cached.optLong("statusTime", 0L)
            if (at in 1 until previous.optLong("statusTime", 0L)) return previous
            val ourLock = previous.optJSONObject("basicVehicleStatus")?.opt("lockStatus")
            val keepLock = ourLock != null && at in 1 until previous.optLong(LOCK_SET_AT, 0L)
            val merged = deepMerge(previous, cached)
            if (keepLock) merged.optJSONObject("basicVehicleStatus")?.put("lockStatus", ourLock)
            return merged
        }

        /** Copy non-null values from [update] into [base], recursing into nested objects. */
        fun deepMerge(base: JSONObject, update: JSONObject): JSONObject {
            val keys = update.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (update.isNull(k)) continue
                val v = update.get(k)
                val existing = base.optJSONObject(k)
                if (v is JSONObject && existing != null) deepMerge(existing, v) else base.put(k, v)
            }
            return base
        }
    }
}
