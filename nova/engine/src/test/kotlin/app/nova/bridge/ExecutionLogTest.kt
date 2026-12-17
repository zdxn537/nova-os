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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExecutionLogTest {

    private fun winterStart(enabled: Boolean = true) = Automation(
        id = "winterstart",
        name = "Winterstart",
        enabled = enabled,
        triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
        conditions = Condition.Compare(SignalKey("temp.outside"), Op.LE, SignalValue.Num(0.0)),
        actions = listOf(
            ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(3.0)),
            ActionStep.Vehicle("sunroof.position", SignalValue.Num(0.0)),
        ),
    )

    private fun run(automation: Automation, outside: Double?): ExecutionLog {
        val vehicle = SimulatedVehicle(clockMs = 1_000)
        vehicle.defineActuator("seat.heat.driver", "seat.heat.driver.state")
        // sunroof.position ist absichtlich nicht definiert -> Fahrzeug lehnt ab.
        outside?.let { vehicle.setSignal("temp.outside", SignalValue.Num(it)) }
        val overrides = ManualOverrideRegistry()
        val log = ExecutionLog()
        BridgeOrchestrator(
            AutomationEngine(listOf(automation), overrides), vehicle, vehicle, overrides,
            clock = vehicle::now, executions = log,
        ).start()
        vehicle.fireEvent("vehicle.power", "ON")
        return log
    }

    @Test
    fun `records each step with the vehicle answer`() {
        val log = run(winterStart(), outside = -3.0)
        val entry = log.entries.single()
        assertEquals("winterstart", entry.automationId)
        assertEquals("vehicle.power=ON", entry.trigger)
        assertEquals(1_000, entry.atMs)
        val ran = entry.outcome as ExecutionLog.Outcome.Ran
        assertEquals(AutomationEngine.Branch.THEN, ran.branch)
        assertEquals(listOf("seat.heat.driver" to true, "sunroof.position" to false), ran.steps.map { it.actuator to it.ok })
        assertEquals("3", ran.steps[0].value)
        assertFalse(ran.succeeded)
    }

    @Test
    fun `records why an automation did not run`() {
        val log = run(winterStart(), outside = 10.0)
        val skipped = log.entries.single().outcome as ExecutionLog.Outcome.Skipped
        assertEquals(AutomationEngine.SkipReason.CONDITION_NOT_MET, skipped.reason)
    }

    @Test
    fun `switched-off automations stay out of the history`() {
        assertEquals(0, run(winterStart(enabled = false), outside = -3.0).size)
    }

    @Test
    fun `ring buffer keeps the newest entries`() {
        val log = ExecutionLog(capacity = 3)
        repeat(5) { i ->
            log.add(ExecutionLog.Entry(i.toLong(), "a$i", "t", ExecutionLog.Outcome.Skipped(AutomationEngine.SkipReason.COOLDOWN)))
        }
        assertEquals(listOf("a4", "a3", "a2"), log.entries.map { it.automationId })
    }

    @Test
    fun `json round trip keeps everything and skips broken entries`() {
        val log = run(winterStart(), outside = -3.0)
        log.add(ExecutionLog.Entry(2_000, "x", "manual=x", ExecutionLog.Outcome.Skipped(AutomationEngine.SkipReason.RATE_LIMIT)))
        val restored = ExecutionLog.fromJson(log.toJson())
        assertEquals(log.entries, restored.entries)

        val damaged = log.toJson().replaceFirst("\"RATE_LIMIT\"", "\"NOPE\"")
        assertEquals(1, ExecutionLog.fromJson(damaged).size)
        assertTrue(ExecutionLog.fromJson("kein json").entries.isEmpty())
    }
}
