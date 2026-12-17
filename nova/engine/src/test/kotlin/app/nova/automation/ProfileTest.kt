package app.nova.automation

import app.nova.bridge.ActionResult
import app.nova.bridge.BridgeOrchestrator
import app.nova.bridge.SimulatedVehicle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ProfileTest {

    private fun loadVehicleProfile(): VehicleProfile {
        val candidates = listOf(
            "../vehicle-profiles/seal-u-dmi-dilink3.json",
            "nova/vehicle-profiles/seal-u-dmi-dilink3.json",
        )
        val file = candidates.map { File(it) }.firstOrNull { it.exists() }
            ?: error("Profil nicht gefunden; cwd=${File("").absolutePath}")
        return VehicleProfileCodec.parse(file.readText())
    }

    private fun num(step: ActionStep): Double = ((step as ActionStep.Vehicle).value as SignalValue.Num).value

    // ---- Vorlagen + Codec ----

    @Test
    fun `seven profile templates load`() {
        val profiles = ProfileTemplates.load()
        assertEquals(7, profiles.size)
        assertTrue(profiles.any { it.id == "persoenlich" })
        assertTrue(profiles.any { it.id == "park" })
        assertTrue(profiles.any { it.id == "winter-komfort" })
        assertTrue(profiles.any { it.id == "defrost-schnell" })
        assertTrue(profiles.first { it.id == "defrost-schnell" }.experimental)
    }

    @Test
    fun `encode then parse round trips`() {
        val original = ProfileTemplates.load().first { it.id == "sommer-kuehl" }
        val reparsed = ProfileCodec.parse(ProfileCodec.encode(original))
        assertEquals(original.id, reparsed.id)
        assertEquals(original.name, reparsed.name)
        assertEquals(original.description, reparsed.description)
        assertEquals(original.experimental, reparsed.experimental)
        assertEquals(original.settings, reparsed.settings)
    }

    // ---- Auflösung ----

    @Test
    fun `nested profile expands base first then overrides`() {
        val registry = ProfileTemplates.registry()
        val result = ProfileResolver.resolveProfile("winter-komfort", registry)

        // komfort-basis wird vor winter-komfort entfaltet, aber beide gezählt.
        assertEquals(listOf("winter-komfort", "komfort-basis"), result.activated)
        assertTrue(result.unknownProfiles.isEmpty())
        assertTrue(result.cyclicProfiles.isEmpty())

        // Nur Vehicle/Wait, keine ActivateProfile mehr.
        assertTrue(result.steps.all { it is ActionStep.Vehicle || it is ActionStep.Wait })

        // Basis setzt 21 Grad, winter-komfort ueberschreibt danach auf 22.
        val targets = result.steps.filterIsInstance<ActionStep.Vehicle>()
            .filter { it.actuator == "climate.target.driver" }
        assertEquals(listOf(21.0, 22.0), targets.map { (it.value as SignalValue.Num).value })
    }

    @Test
    fun `unknown profile reference is reported not thrown`() {
        val registry = ProfileRegistry(
            listOf(Profile("x", "X", settings = listOf(ActionStep.ActivateProfile("fehlt")))),
        )
        val result = ProfileResolver.resolveProfile("x", registry)
        assertEquals(listOf("fehlt"), result.unknownProfiles)
        assertTrue(result.steps.isEmpty())
    }

    @Test
    fun `cycle is detected and does not loop forever`() {
        val a = Profile("a", "A", settings = listOf(ActionStep.ActivateProfile("b")))
        val b = Profile("b", "B", settings = listOf(ActionStep.ActivateProfile("a")))
        val result = ProfileResolver.resolveProfile("a", ProfileRegistry(listOf(a, b)))
        assertEquals(listOf("a"), result.cyclicProfiles)
    }

    // ---- Fähigkeitsprüfung ----

    @Test
    fun `winter-komfort actuators are unverified so unlock needed but runnable`() {
        val vehicle = loadVehicleProfile()
        val report = CapabilityFilter.evaluate("winter-komfort", ProfileTemplates.registry(), vehicle)
        assertTrue(report.resolvable)
        assertFalse(report.readyToEnable)        // alle writes unverified -> Freischaltassistent
        assertTrue(report.runnableAfterUnlock)   // alle Aktoren am Fahrzeug vorhanden
        assertTrue(
            report.actuators.all { it.status == CapabilityFilter.ActuatorStatus.UNVERIFIED },
        )
        assertTrue(report.actuators.first { it.actuator == "wheel.heat" }.experimental)
    }

    @Test
    fun `profile with unknown actuator marks it unavailable`() {
        val vehicle = loadVehicleProfile()
        val reg = ProfileRegistry(
            listOf(Profile("p", "P", settings = listOf(ActionStep.Vehicle("nicht.da", SignalValue.Num(1.0))))),
        )
        val report = CapabilityFilter.evaluate("p", reg, vehicle)
        assertEquals(CapabilityFilter.ActuatorStatus.UNAVAILABLE, report.actuators.single().status)
        assertFalse(report.runnableAfterUnlock)
    }

    // ---- Ausführung im Simulator über die Bridge ----

    @Test
    fun `activating a profile applies its vehicle steps on the simulated car`() {
        val vehicle = SimulatedVehicle().apply {
            defineActuator("climate.power", "climate.power.state")
            defineActuator("climate.mode", "climate.mode.state")
            defineActuator("climate.target.driver", "climate.target.state")
            defineActuator("ambient.brightness", "ambient.brightness.state")
            defineActuator("climate.fan", "climate.fan.state")
        }
        val automation = Automation(
            id = "nachtfahrt",
            name = "Nachtfahrt",
            triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
            actions = listOf(ActionStep.ActivateProfile("nacht-ambiente")),
        )
        val engine = AutomationEngine(listOf(automation))
        val orchestrator = BridgeOrchestrator(
            engine = engine,
            source = vehicle,
            sink = vehicle,
            overrides = ManualOverrideRegistry(),
            clock = vehicle::now,
            profiles = ProfileTemplates.registry(),
        )
        orchestrator.start()
        vehicle.fireEvent("vehicle.power", "ON")

        // Log: 1 Marker (ActivateProfile) + 2 Fahrzeugschritte.
        val marker = orchestrator.log.filter { it.step is ActionStep.ActivateProfile }
        assertEquals(1, marker.size)
        val applied = orchestrator.log.filter { it.step is ActionStep.Vehicle }
        assertEquals(2, applied.size)
        assertTrue(applied.all { it.result == ActionResult.Applied })
        assertEquals(2.0, num(applied.first { (it.step as ActionStep.Vehicle).actuator == "ambient.brightness" }.step))
    }
}
