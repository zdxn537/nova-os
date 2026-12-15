package app.nova.bridge

import app.nova.automation.ActionStep
import app.nova.automation.Automation
import app.nova.automation.AutomationEngine
import app.nova.automation.Condition
import app.nova.automation.ManualOverrideRegistry
import app.nova.automation.Op
import app.nova.automation.SignalKey
import app.nova.automation.SignalValue
import app.nova.automation.Trigger
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** End-to-End gegen das simulierte Fahrzeug: Engine + Bridge + Senke zusammen. */
class BridgeOrchestratorTest {

    private fun winterStart() = Automation(
        id = "winterstart",
        name = "Winterstart",
        triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
        conditions = Condition.Compare(SignalKey("temp.outside"), Op.LE, SignalValue.Num(0.0)),
        actions = listOf(
            ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(3.0)),
            ActionStep.Vehicle("climate.target.driver", SignalValue.Num(23.0)),
        ),
    )

    private fun setup(): Triple<SimulatedVehicle, BridgeOrchestrator, ManualOverrideRegistry> {
        val vehicle = SimulatedVehicle()
        vehicle.defineActuator("seat.heat.driver", "seat.heat.driver.state")
        vehicle.defineActuator("climate.target.driver", "climate.target.driver.state")
        val overrides = ManualOverrideRegistry()
        val engine = AutomationEngine(listOf(winterStart()), overrides)
        val orch = BridgeOrchestrator(engine, vehicle, vehicle, overrides, clock = vehicle::now)
        orch.start()
        return Triple(vehicle, orch, overrides)
    }

    @Test
    fun `winter start applies both actions on cold power-on`() {
        val (vehicle, orch, _) = setup()
        vehicle.setSignal("temp.outside", SignalValue.Num(-4.0))
        vehicle.fireEvent("vehicle.power", "ON")

        assertEquals(2, orch.log.size)
        assertTrue(orch.log.all { it.result == ActionResult.Applied })
        assertEquals(
            listOf("seat.heat.driver", "climate.target.driver"),
            orch.log.map { (it.step as ActionStep.Vehicle).actuator },
        )
    }

    @Test
    fun `no actions when warm`() {
        val (vehicle, orch, _) = setup()
        vehicle.setSignal("temp.outside", SignalValue.Num(12.0))
        vehicle.fireEvent("vehicle.power", "ON")
        assertTrue(orch.log.isEmpty())
    }

    @Test
    fun `manual change locks actuator and a manual-triggered automation skips it`() {
        val vehicle = SimulatedVehicle()
        vehicle.defineActuator("seat.heat.driver", "seat.heat.driver.state")
        val overrides = ManualOverrideRegistry()
        // Automation auf manuellen Schnellzugriff, die genau diesen Aktor setzen will.
        val quick = Automation(
            id = "warmup", name = "Aufwärmen",
            triggers = listOf(Trigger.Manual("warmup")),
            actions = listOf(ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(3.0))),
        )
        val engine = AutomationEngine(listOf(quick), overrides)
        val orch = BridgeOrchestrator(engine, vehicle, vehicle, overrides, clock = vehicle::now)
        orch.start()

        // Nutzer dreht die Sitzheizung von Hand -> Aktor gesperrt.
        vehicle.userChanges("seat.heat.driver", SignalValue.Num(1.0))
        assertTrue(overrides.isLocked("seat.heat.driver"))

        // Manueller Schnellzugriff feuert, aber der gesperrte Aktor wird verworfen.
        vehicle.fireEvent(AutomationEngine.MANUAL_EVENT_TYPE, "warmup")
        assertTrue(orch.log.isEmpty())
    }

    @Test
    fun `unknown outside temperature does not fire`() {
        val (vehicle, orch, _) = setup()
        // temp.outside nie gesetzt -> UNKNOWN
        vehicle.fireEvent("vehicle.power", "ON")
        assertTrue(orch.log.isEmpty())
    }
}
