package dev.mgwidget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {
    private var t = 0L
    private fun r(odo: Double, soc: Int?, range: Double? = soc?.let { it * 5.0 }) = Reading(++t, odo, range, soc)

    @Test fun readingUsesTheCarsTimeAndUnits() {
        val s = JSONObject("""{"statusTime":1700,"basicVehicleStatus":{"mileage":4800,"fuelRangeElec":4670,"extendedData1":90}}""")
        assertEquals(Reading(1_700_000, 480.0, 467.0, 90), Reading.from(s, null, 5))
    }

    @Test fun noReadingWithoutAnOdometer() {
        assertNull(Reading.from(JSONObject("""{"basicVehicleStatus":{"fuelRangeElec":4670,"extendedData1":90}}"""), null, 5))
        assertNull(Reading.from(null, null, 5))
    }

    @Test fun batteryComesFromTheChargingReplyWhenTheStatusLacksIt() {
        val s = JSONObject("""{"basicVehicleStatus":{"mileage":4800,"fuelRangeElec":4670}}""")
        val c = JSONObject("""{"chrgMgmtData":{"bmsPackSOCDsp":786}}""")
        assertEquals(Reading(5, 480.0, 467.0, 78), Reading.from(s, c, 5))
    }

    @Test fun onlyChangesAreKept() {
        val a = Reading(10, 100.0, 300.0, 60)
        assertTrue(Reading.isNew(null, a))
        assertFalse("repeat", Reading.isNew(a, a.copy(timeMillis = 20)))
        assertFalse("older", Reading.isNew(a, a.copy(timeMillis = 5, socPercent = 61)))
        assertFalse("odometer back", Reading.isNew(a, a.copy(timeMillis = 20, odometerKm = 99.0)))
        assertTrue(Reading.isNew(a, a.copy(timeMillis = 20, rangeKm = 299.0)))
    }

    @Test fun linesRoundTrip() {
        listOf(Reading(10, 100.5, 300.0, 60), Reading(10, 100.5, null, null)).forEach { assertEquals(it, Reading.parse(it.toLine())) }
        assertNull(Reading.parse("10,100"))
    }

    @Test fun plainDrive() {
        val u = Efficiency.total(listOf(r(100.0, 80), r(130.0, 73), r(150.0, 70)))
        assertEquals(50.0, u.distanceKm, 0.01)
        assertEquals(10, u.socUsed)
        assertEquals(5.0, u.kmPerKwh(100.0)!!, 0.01)
        assertEquals(100, u.rangeAccuracyPercent)
    }

    @Test fun chargingIsLeftOut() {
        // 80 to 70 over 50 km, slow charge in 1% steps back to 75, then 75 to 65 over 40 km.
        val log = listOf(r(100.0, 80), r(150.0, 70), r(150.0, 71), r(150.0, 72), r(150.0, 73), r(150.0, 74), r(150.0, 75), r(190.0, 65))
        val u = Efficiency.total(log)
        assertEquals(90.0, u.distanceKm, 0.01)
        assertEquals(20, u.socUsed)
        assertEquals(40.0, Efficiency.stretches(log).last().distanceKm, 0.01)
    }

    @Test fun flickeringBatteryPercentDoesNotAddUp() {
        val u = Efficiency.total(listOf(r(100.0, 80), r(100.0, 79), r(100.0, 80), r(100.0, 79), r(100.0, 80), r(150.0, 70), r(150.0, 71), r(150.0, 70)))
        assertEquals(10, u.socUsed)
    }

    @Test fun regenerationIsNotACharge() {
        val log = listOf(r(100.0, 80), r(130.0, 72), r(135.0, 73), r(150.0, 70))
        assertEquals(1, Efficiency.stretches(log).size)
        assertEquals(10, Efficiency.total(log).socUsed)
    }

    @Test fun chargeHiddenBetweenTwoReadingsIsLeftOut() {
        val u = Efficiency.total(listOf(r(100.0, 80), r(150.0, 70), r(400.0, 68), r(440.0, 60)))
        assertEquals(90.0, u.distanceKm, 0.01)
        assertEquals(18, u.socUsed)
    }

    @Test fun parkedUseCounts() =
        assertEquals(12, Efficiency.total(listOf(r(100.0, 80), r(150.0, 70), r(150.0, 68))).socUsed)

    @Test fun tooLittleDataGivesNoFigure() {
        val u = Efficiency.total(listOf(r(100.0, 80), r(110.0, 78)))
        assertNull(u.kmPerKwh(96.5))
        assertNull(u.rangeAccuracyPercent)
        assertNull(Efficiency.total(emptyList()).kmPerKwh(96.5))
    }

    @Test fun readingsWithoutBatteryAreSkipped() =
        assertEquals(10, Efficiency.total(listOf(r(100.0, 80), r(120.0, null), r(150.0, 70))).socUsed)

    @Test fun plates() {
        assertEquals("AB12 CDE", Registration.tidy(" ab12cde "))
        assertEquals("AB12 CDE", Registration.tidy("AB1 2CDE"))
        assertEquals("L33 MG", Registration.tidy("l33  mg"))
        assertNull(Registration.tidy("  "))
    }
}
