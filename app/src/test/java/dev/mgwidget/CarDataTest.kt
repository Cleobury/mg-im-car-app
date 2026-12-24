package dev.mgwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Values from the community client's captured charging reply (test_charge_info_resp.py). */
class CarDataTest {
    private fun charge(fuelRange: String, cluster: Int) = JSONObject(
        """{"chrgMgmtData":{"bmsPackSOCDsp":786,"bmsEstdElecRng":358,"clstrElecRngToEPT":$cluster},
            "rvsChargeStatus":{"fuelRangeElec":$fuelRange}}""",
    )

    private val status = JSONObject("""{"basicVehicleStatus":{"extendedData1":63,"fuelRangeElec":2740}}""")

    @Test fun rangeIsTheDisplayedOneNotTheBatteryEstimate() =
        assertEquals(330.0, CarSnapshot.from(null, charge("3300", 330)).rangeKm!!, 0.01)

    @Test fun rangeFallsBackToTheClusterFigure() =
        assertEquals(331.0, CarSnapshot.from(null, charge("-128", 331)).rangeKm!!, 0.01)

    @Test fun batteryEstimateIsNeverUsed() =
        assertNull(CarSnapshot.from(null, charge("0", 0)).rangeKm)

    @Test fun newerStatusWins() =
        assertEquals(274.0, CarSnapshot.from(status, charge("3300", 330), preferStatus = true).rangeKm!!, 0.01)

    private fun status(at: Long, lock: Int, range: Int, lockSetAt: Long? = null) = org.json.JSONObject(
        """{"statusTime":$at,${lockSetAt?.let { "\"appLockSetAt\":$it," } ?: ""}"basicVehicleStatus":{"lockStatus":$lock,"fuelRangeElec":$range}}""",
    )
    private fun merged(a: org.json.JSONObject, b: org.json.JSONObject) = CarRepository.mergeCached(a, b).let {
        Triple(it.getLong("statusTime"), it.getJSONObject("basicVehicleStatus").getInt("lockStatus"), it.getJSONObject("basicVehicleStatus").getInt("fuelRangeElec"))
    }

    @Test fun olderSavedStatusDoesNotReplaceLiveOne() =
        org.junit.Assert.assertEquals(Triple(2000L, 1, 2900), merged(status(2000, 1, 2900), status(1000, 0, 3500)))

    @Test fun newerSavedStatusIsTaken() =
        org.junit.Assert.assertEquals(Triple(3000L, 0, 2500), merged(status(2000, 1, 2900, 2500), status(3000, 0, 2500)))

    @Test fun savedStatusFromBeforeOurLockKeepsTheLock() =
        org.junit.Assert.assertEquals(Triple(2100L, 1, 2800), merged(status(2000, 1, 2900, 2500), status(2100, 0, 2800)))
}
