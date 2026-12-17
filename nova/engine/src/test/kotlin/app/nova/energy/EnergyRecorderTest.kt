package app.nova.energy

import app.nova.energy.EnergyRecorder.Companion.DAY_MS
import app.nova.energy.EnergyRecorder.Companion.MINUTE_MS
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnergyRecorderTest {

    private fun summary(soc: Double? = 68.0, fuel: Double? = 52.0, mode: EnergyMode = EnergyMode.HEV, charging: Boolean = false) =
        EnergySummary(soc, fuel, 74.0, 486.0, mode, charging)

    @Test
    fun `identical values are never stored twice`() {
        val r = EnergyRecorder()
        assertTrue(r.record(summary(), 0))
        assertFalse(r.record(summary(), 2 * DAY_MS / 7))
        assertEquals(1, r.samples.size)
    }

    @Test
    fun `small changes wait for the interval, big ones are stored at once`() {
        val r = EnergyRecorder(minIntervalMs = 5 * MINUTE_MS)
        r.record(summary(soc = 68.0), 0)
        assertFalse(r.record(summary(soc = 67.6), MINUTE_MS))
        assertTrue(r.record(summary(soc = 67.0), 2 * MINUTE_MS))
        assertTrue(r.record(summary(soc = 66.8), 8 * MINUTE_MS))
        assertTrue(r.record(summary(soc = 66.8, charging = true), 8 * MINUTE_MS + 1))
        assertTrue(r.record(summary(soc = 66.8, charging = true, mode = EnergyMode.EV), 8 * MINUTE_MS + 2))
        assertEquals(5, r.samples.size)
    }

    @Test
    fun `old samples drop out and a clock going back is ignored`() {
        val r = EnergyRecorder(retentionMs = DAY_MS)
        r.record(summary(soc = 70.0), 0)
        r.record(summary(soc = 60.0), DAY_MS / 2)
        r.record(summary(soc = 50.0), DAY_MS + DAY_MS / 4)
        assertEquals(listOf(60.0, 50.0), r.samples.map { it.socPercent })
        assertFalse(r.record(summary(soc = 40.0), 10))
        assertEquals(listOf(50.0), r.since(DAY_MS).map { it.socPercent })
    }

    @Test
    fun `totals add up charging, driving and fuel`() {
        val r = EnergyRecorder()
        r.record(summary(soc = 40.0, fuel = 54.0, charging = true), 0)
        r.record(summary(soc = 90.0, fuel = 54.0, charging = true), 100)
        r.record(summary(soc = 90.0, fuel = 54.0), 200)
        r.record(summary(soc = 70.0, fuel = null), 300)
        r.record(summary(soc = 65.0, fuel = 51.0), 400)
        val t = r.totals(0, 500)
        assertEquals(50.0, t.batteryGained, 1e-9)
        assertEquals(25.0, t.batteryUsed, 1e-9)
        assertEquals(0.0, t.fuelUsed, 1e-9) // Lücke bei 300: kein Verbrauch geschätzt
        assertEquals(listOf(0L..200L), t.chargingSpans)
        assertEquals(listOf(100L..500L), EnergyRecorder().apply { record(summary(charging = true), 100) }.totals(0, 500).chargingSpans)
    }

    @Test
    fun `csv round trip keeps unknown values empty`() {
        val r = EnergyRecorder()
        r.record(summary(soc = 68.0, fuel = null), 1_000)
        r.record(summary(soc = 66.5, fuel = 51.0, charging = true), 2_000)
        val csv = r.toCsv()
        assertTrue(csv.startsWith(EnergyRecorder.CSV_HEADER))
        assertTrue(csv.contains("1000,68,,74,486,HEV,0"))
        val restored = EnergyRecorder.fromCsv(csv + "kaputt,1\n", nowMs = 3_000)
        assertEquals(r.samples, restored.samples)
    }
}
