package app.nova.energy

import app.nova.automation.MapSignalSnapshot
import app.nova.automation.Quality
import app.nova.automation.Sample
import app.nova.automation.SignalKey
import app.nova.automation.SignalValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnergyTest {

    @Test
    fun `summarize reads values and sums total range`() {
        val snap = MapSignalSnapshot.of(
            0,
            "battery.soc" to SignalValue.Num(60.0),
            "fuel.level" to SignalValue.Num(50.0),
            "range.electric" to SignalValue.Num(40.0),
            "range.fuel" to SignalValue.Num(500.0),
            "energy.mode" to SignalValue.Enum("HEV"),
            "charging.state" to SignalValue.Enum("IDLE"),
        )
        val s = EnergyAdvisor.summarize(snap)
        assertEquals(EnergyMode.HEV, s.mode)
        assertEquals(540.0, s.totalRangeKm)
        assertFalse(s.charging)
    }

    @Test
    fun `charging state other than idle counts as charging`() {
        val snap = MapSignalSnapshot.of(0, "charging.state" to SignalValue.Enum("CHARGING"))
        assertTrue(EnergyAdvisor.summarize(snap).charging)
    }

    @Test
    fun `unknown mode and missing ranges stay null`() {
        val snap = MapSignalSnapshot.of(0, "battery.soc" to SignalValue.Num(10.0))
        val s = EnergyAdvisor.summarize(snap)
        assertEquals(EnergyMode.UNKNOWN, s.mode)
        assertNull(s.totalRangeKm)
        assertNull(s.fuelRangeKm)
    }

    @Test
    fun `stale signal is ignored`() {
        val snap = MapSignalSnapshot(
            mapOf(SignalKey("battery.soc") to Sample(SignalValue.Num(5.0), 0, Quality.STALE)),
        )
        assertNull(EnergyAdvisor.summarize(snap).socPercent)
    }

    @Test
    fun `hints flag low battery low fuel and critical range`() {
        val snap = MapSignalSnapshot.of(
            0,
            "battery.soc" to SignalValue.Num(10.0),
            "fuel.level" to SignalValue.Num(5.0),
            "range.electric" to SignalValue.Num(10.0),
            "range.fuel" to SignalValue.Num(15.0),
            "charging.state" to SignalValue.Enum("CHARGING"),
        )
        val hints = EnergyAdvisor.hints(snap)
        assertTrue(hints.containsAll(listOf(
            EnergyHint.BATTERY_LOW, EnergyHint.FUEL_LOW, EnergyHint.CHARGING, EnergyHint.RANGE_CRITICAL,
        )))
    }

    @Test
    fun `healthy state yields no hints`() {
        val snap = MapSignalSnapshot.of(
            0,
            "battery.soc" to SignalValue.Num(80.0),
            "fuel.level" to SignalValue.Num(70.0),
            "range.electric" to SignalValue.Num(50.0),
            "range.fuel" to SignalValue.Num(600.0),
            "charging.state" to SignalValue.Enum("IDLE"),
        )
        assertTrue(EnergyAdvisor.hints(snap).isEmpty())
    }
}
