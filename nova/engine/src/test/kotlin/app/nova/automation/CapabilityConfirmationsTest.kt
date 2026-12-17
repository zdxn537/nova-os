package app.nova.automation

import app.nova.automation.CapabilityConfirmations.Verdict
import app.nova.bridge.ActionResult
import app.nova.bridge.SimulatedVehicle
import app.nova.bridge.ValidatingSink
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class CapabilityConfirmationsTest {

    private val vehicle: VehicleProfile by lazy {
        val file = listOf("../vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.first { it.exists() }
        VehicleProfileCodec.parse(file.readText())
    }

    private val winterStart = Automation(
        id = "w", name = "Winter",
        triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
        actions = listOf(ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(3.0))),
    )

    @Test
    fun `confirming a function makes automations using it ready`() {
        assertFalse(CapabilityFilter.evaluate(winterStart, vehicle).readyToEnable)
        val confirmed = CapabilityConfirmations.apply(vehicle, mapOf("seat.heat.driver" to Verdict.CONFIRMED))
        assertTrue(CapabilityFilter.evaluate(winterStart, confirmed).readyToEnable)
    }

    @Test
    fun `a failed function is switched off and the bridge refuses it`() {
        val failed = CapabilityConfirmations.apply(vehicle, mapOf("seat.heat.driver" to Verdict.FAILED))
        assertFalse(failed.write("seat.heat.driver")!!.available)
        val sim = SimulatedVehicle().apply { defineActuator("seat.heat.driver", "seat.heat.driver") }
        val result = ValidatingSink(failed, sim).apply(ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(2.0)))
        assertEquals(ActionResult.Unavailable, result)
    }

    @Test
    fun `stationary functions are only tested in P at standstill`() {
        val sunroof = vehicle.write("sunroof")!!
        val sim = SimulatedVehicle()
        sim.setSignal("vehicle.gear", SignalValue.Enum("D"))
        sim.setSignal("speed.current", SignalValue.Num(30.0))
        assertFalse(CapabilityConfirmations.mayTest(sunroof, sim.snapshot()))
        sim.setSignal("vehicle.gear", SignalValue.Enum("P"))
        sim.setSignal("speed.current", SignalValue.Num(0.0))
        assertTrue(CapabilityConfirmations.mayTest(sunroof, sim.snapshot()))
        assertTrue(CapabilityConfirmations.mayTest(vehicle.write("seat.heat.driver")!!, SimulatedVehicle().snapshot()))
    }

    @Test
    fun `test values are valid, visible and differ from the current state`() {
        for (spec in vehicle.writes.values) {
            val value = CapabilityConfirmations.testValue(spec, null) ?: continue
            assertTrue(spec.accepts(value), "${spec.actuator}=$value")
        }
        val temp = vehicle.write("climate.target.driver")!!
        assertEquals(SignalValue.Num(22.0), CapabilityConfirmations.testValue(temp, SignalValue.Num(20.0)))
        assertEquals(SignalValue.Num(16.0), CapabilityConfirmations.testValue(temp, SignalValue.Num(22.0)))
        assertEquals(SignalValue.Bool(false), CapabilityConfirmations.testValue(vehicle.write("climate.power")!!, SignalValue.Bool(true)))
    }

    @Test
    fun `verdicts round trip and ignore garbage`() {
        val verdicts = mapOf("a" to Verdict.CONFIRMED, "b" to Verdict.FAILED)
        assertEquals(verdicts, CapabilityConfirmations.decode(CapabilityConfirmations.encode(verdicts) + "\nkaputt\nc=VIELLEICHT"))
    }
}
