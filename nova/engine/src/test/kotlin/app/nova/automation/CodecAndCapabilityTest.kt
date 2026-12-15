package app.nova.automation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class CodecAndCapabilityTest {

    private fun loadProfile(): VehicleProfile {
        val candidates = listOf(
            "../vehicle-profiles/seal-u-dmi-dilink3.json",
            "nova/vehicle-profiles/seal-u-dmi-dilink3.json",
        )
        val file = candidates.map { File(it) }.firstOrNull { it.exists() }
            ?: error("Profil nicht gefunden; cwd=${File("").absolutePath}")
        return VehicleProfileCodec.parse(file.readText())
    }

    @Test
    fun `all eight templates parse`() {
        val templates = AutomationTemplates.load()
        assertEquals(8, templates.size)
        assertTrue(templates.any { it.id == "winterstart" })
        assertTrue(templates.any { it.id == "scheibenbeschlag" })
    }

    @Test
    fun `winterstart template maps correctly`() {
        val w = AutomationTemplates.load().first { it.id == "winterstart" }
        assertEquals(50, w.priority)
        assertEquals(2, w.limits.maxRunsPerHour)
        // Trigger power ON
        assertEquals(Trigger.OnEvent("vehicle.power", "ON"), w.triggers.single())
        // 5 Aktionen inkl. Wait
        assertEquals(5, w.actions.size)
        assertTrue(w.actions.any { it is ActionStep.Wait && it.millis == 600000L })
    }

    @Test
    fun `encode then parse round trips`() {
        val original = AutomationTemplates.load().first { it.id == "schiebedach" }
        val reparsed = AutomationCodec.parse(AutomationCodec.encode(original))
        assertEquals(original.id, reparsed.id)
        assertEquals(original.triggers, reparsed.triggers)
        assertEquals(original.conditions, reparsed.conditions)
        assertEquals(original.actions, reparsed.actions)
    }

    @Test
    fun `profile marks inside temperature and rain unavailable`() {
        val p = loadProfile()
        assertFalse(p.read("temp.inside")!!.available)
        assertFalse(p.read("rain.detected")!!.available)
        assertTrue(p.read("temp.outside")!!.available)
    }

    @Test
    fun `profile write specs are unverified pending vehicle validation`() {
        val p = loadProfile()
        assertFalse(p.write("sunroof")!!.verified)
        assertFalse(p.write("climate.target.driver")!!.verified)
        assertEquals("stationary", p.write("sunroof")!!.guard)
        assertTrue(p.write("wheel.heat")!!.experimental)
    }

    @Test
    fun `winterstart actuators are unverified so not ready to enable`() {
        val p = loadProfile()
        val w = AutomationTemplates.load().first { it.id == "winterstart" }
        val report = CapabilityFilter.evaluate(w, p)
        assertFalse(report.readyToEnable)          // unbestätigt -> Freischaltassistent
        assertTrue(report.runnableAfterUnlock)     // alle Aktoren vorhanden
        assertTrue(report.missingSignals.isEmpty())
        assertTrue(
            report.actuators.all { it.status == CapabilityFilter.ActuatorStatus.UNVERIFIED },
        )
        assertTrue(report.actuators.first { it.actuator == "wheel.heat" }.experimental)
    }

    @Test
    fun `condition on unavailable signal is reported missing`() {
        val p = loadProfile()
        val a = Automation(
            id = "beschlag-auto",
            name = "Beschlag",
            triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
            conditions = Condition.Compare(SignalKey("temp.inside"), Op.GT, SignalValue.Num(20.0)),
            actions = listOf(ActionStep.Vehicle("climate.power", SignalValue.Bool(true))),
        )
        val report = CapabilityFilter.evaluate(a, p)
        assertEquals(listOf("temp.inside"), report.missingSignals)
        assertFalse(report.runnableAfterUnlock)
    }

    @Test
    fun `unknown actuator is unavailable`() {
        val p = loadProfile()
        val a = Automation(
            id = "x", name = "X",
            triggers = listOf(Trigger.Manual("x")),
            actions = listOf(ActionStep.Vehicle("nonexistent.actuator", SignalValue.Num(1.0))),
        )
        val report = CapabilityFilter.evaluate(a, p)
        assertEquals(CapabilityFilter.ActuatorStatus.UNAVAILABLE, report.actuators.single().status)
    }
}
