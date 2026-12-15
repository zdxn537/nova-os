package app.nova.automation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutomationEngineTest {

    private val powerOn = Event("vehicle.power", "ON")

    private fun winterStart() = Automation(
        id = "winterstart",
        name = "Winterstart",
        priority = 50,
        triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
        conditions = Condition.Compare(SignalKey("temp.outside"), Op.LE, SignalValue.Num(0.0)),
        actions = listOf(
            ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(3.0)),
            ActionStep.Vehicle("climate.target.driver", SignalValue.Num(23.0)),
        ),
    )

    @Test
    fun `fires THEN when trigger and condition hold`() {
        val engine = AutomationEngine(listOf(winterStart()))
        val snap = MapSignalSnapshot.of(1000, "temp.outside" to SignalValue.Num(-5.0))
        val decisions = engine.onEvent(powerOn, snap, nowMs = 1000)
        val fired = decisions.single() as AutomationEngine.Decision.Fired
        assertEquals(AutomationEngine.Branch.THEN, fired.branch)
        assertEquals(2, fired.plan.size)
    }

    @Test
    fun `skips when condition not met and no else`() {
        val engine = AutomationEngine(listOf(winterStart()))
        val snap = MapSignalSnapshot.of(1000, "temp.outside" to SignalValue.Num(10.0))
        val d = engine.onEvent(powerOn, snap, 1000).single()
        assertEquals(
            AutomationEngine.Decision.Skipped("winterstart", AutomationEngine.SkipReason.CONDITION_NOT_MET),
            d,
        )
    }

    @Test
    fun `unknown condition does not fire THEN but takes ELSE`() {
        val a = winterStart().copy(
            elseActions = listOf(ActionStep.Vehicle("ambient.color", SignalValue.Enum("WHITE"))),
        )
        val engine = AutomationEngine(listOf(a))
        // temp.outside fehlt -> UNKNOWN
        val snap = MapSignalSnapshot.of(1000)
        val fired = engine.onEvent(powerOn, snap, 1000).single() as AutomationEngine.Decision.Fired
        assertEquals(AutomationEngine.Branch.ELSE, fired.branch)
        assertEquals("ambient.color", (fired.plan.single() as ActionStep.Vehicle).actuator)
    }

    @Test
    fun `trigger value mismatch does not fire`() {
        val engine = AutomationEngine(listOf(winterStart()))
        val snap = MapSignalSnapshot.of(1000, "temp.outside" to SignalValue.Num(-5.0))
        val decisions = engine.onEvent(Event("vehicle.power", "OFF"), snap, 1000)
        assertTrue(decisions.isEmpty())
    }

    @Test
    fun `manual override drops the locked actuator only`() {
        val overrides = ManualOverrideRegistry().apply { lock("seat.heat.driver") }
        val engine = AutomationEngine(listOf(winterStart()), overrides)
        val snap = MapSignalSnapshot.of(1000, "temp.outside" to SignalValue.Num(-5.0))
        val fired = engine.onEvent(powerOn, snap, 1000).single() as AutomationEngine.Decision.Fired
        assertEquals(listOf("seat.heat.driver"), fired.droppedForManual)
        assertEquals(1, fired.plan.size)
        assertEquals("climate.target.driver", (fired.plan.single() as ActionStep.Vehicle).actuator)
    }

    @Test
    fun `cooldown blocks second run`() {
        val a = winterStart().copy(limits = Limits(cooldownMillis = 60_000))
        val engine = AutomationEngine(listOf(a))
        val snap = MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(-5.0))
        val first = engine.onEvent(powerOn, snap, nowMs = 0)
        assertTrue(first.single() is AutomationEngine.Decision.Fired)
        val second = engine.onEvent(powerOn, snap, nowMs = 30_000).single()
        assertEquals(AutomationEngine.SkipReason.COOLDOWN, (second as AutomationEngine.Decision.Skipped).reason)
        val third = engine.onEvent(powerOn, snap, nowMs = 61_000).single()
        assertTrue(third is AutomationEngine.Decision.Fired)
    }

    @Test
    fun `rate limit blocks beyond maxRunsPerHour`() {
        val a = winterStart().copy(limits = Limits(maxRunsPerHour = 2))
        val engine = AutomationEngine(listOf(a))
        val snap = MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(-5.0))
        assertTrue(engine.onEvent(powerOn, snap, 0).single() is AutomationEngine.Decision.Fired)
        assertTrue(engine.onEvent(powerOn, snap, 1000).single() is AutomationEngine.Decision.Fired)
        val third = engine.onEvent(powerOn, snap, 2000).single()
        assertEquals(AutomationEngine.SkipReason.RATE_LIMIT, (third as AutomationEngine.Decision.Skipped).reason)
    }

    @Test
    fun `higher priority wins actor conflict`() {
        val high = Automation(
            id = "high", name = "Hoch", priority = 100,
            triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
            actions = listOf(ActionStep.Vehicle("climate.target.driver", SignalValue.Num(20.0))),
        )
        val low = Automation(
            id = "low", name = "Niedrig", priority = 10,
            triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
            actions = listOf(ActionStep.Vehicle("climate.target.driver", SignalValue.Num(23.0))),
        )
        val engine = AutomationEngine(listOf(low, high))
        val decisions = engine.onEvent(powerOn, MapSignalSnapshot.of(0), 0)
        val highFired = decisions.first { it.automationId == "high" } as AutomationEngine.Decision.Fired
        val lowFired = decisions.first { it.automationId == "low" } as AutomationEngine.Decision.Fired
        assertEquals(1, highFired.plan.size)
        assertEquals(listOf("climate.target.driver"), lowFired.droppedForConflict)
        assertTrue(lowFired.plan.isEmpty())
    }

    @Test
    fun `manual trigger fires via quick action`() {
        val a = Automation(
            id = "defog", name = "Frontscheibe frei",
            triggers = listOf(Trigger.Manual("defog")),
            actions = listOf(ActionStep.Vehicle("climate.defrost.front", SignalValue.Bool(true))),
        )
        val engine = AutomationEngine(listOf(a))
        val e = Event(AutomationEngine.MANUAL_EVENT_TYPE, "defog")
        assertTrue(engine.onEvent(e, MapSignalSnapshot.of(0), 0).single() is AutomationEngine.Decision.Fired)
    }

    @Test
    fun `cycle detection flags feedback loop and clears acyclic`() {
        val a = Automation(
            id = "a", name = "A",
            triggers = listOf(Trigger.OnEvent("seat.heat.driver.changed")),
            actions = listOf(ActionStep.Vehicle("ambient.color", SignalValue.Enum("RED"))),
        )
        val b = Automation(
            id = "b", name = "B",
            triggers = listOf(Trigger.OnEvent("ambient.color.changed")),
            actions = listOf(ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(1.0))),
        )
        assertTrue(AutomationEngine.hasTriggerActionCycle(listOf(a, b)))
        assertFalse(AutomationEngine.hasTriggerActionCycle(listOf(winterStart())))
    }
}
