package app.nova.automation

import app.nova.bridge.ActionResult
import app.nova.bridge.SimulatedVehicle
import app.nova.bridge.ValidatingSink
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Hält Vorlagen, Komfortprofile und Fahrzeugprofil zueinander stimmig: jede Referenz
 * auflösbar, jeder Wert im zulässigen Bereich. Bricht, sobald eine Vorlage einen Wert
 * setzt, der am Fahrzeug ungültig wäre.
 */
class ConsistencyTest {

    private val vehicle: VehicleProfile by lazy {
        val file = listOf("../vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.firstOrNull { it.exists() } ?: error("Profil nicht gefunden; cwd=${File("").absolutePath}")
        VehicleProfileCodec.parse(file.readText())
    }

    private val registry = ProfileTemplates.registry()

    @Test
    fun `every automation template resolves its profiles and uses valid values`() {
        for (automation in AutomationTemplates.load()) {
            val report = CapabilityFilter.evaluate(automation, vehicle, registry)
            assertEquals(emptyList<String>(), report.unknownProfiles, automation.id)
            assertEquals(emptyList<String>(), report.invalidValues, automation.id)
        }
    }

    @Test
    fun `every comfort profile resolves and uses valid values`() {
        for (profile in registry.all) {
            val report = CapabilityFilter.evaluate(profile.id, registry, vehicle)
            assertTrue(report.resolvable, "${profile.id}: ${report.unknownProfiles} ${report.cyclicProfiles} ${report.invalidValues}")
        }
    }

    @Test
    fun `write spec checks type range and enum names`() {
        val target = vehicle.write("climate.target.driver")!!
        assertTrue(target.accepts(SignalValue.Num(22.0)))
        assertFalse(target.accepts(SignalValue.Num(35.0)))
        assertFalse(target.accepts(SignalValue.Bool(true)))

        val seat = vehicle.write("seat.heat.driver")!!
        assertFalse(seat.accepts(SignalValue.Num(0.0)))
        assertTrue(seat.accepts(SignalValue.Num(5.0)))

        val sunroof = vehicle.write("sunroof")!!
        assertTrue(sunroof.accepts(SignalValue.Enum("tilt")))
        assertFalse(sunroof.accepts(SignalValue.Enum("wide-open")))

        assertTrue(vehicle.write("climate.power")!!.accepts(SignalValue.Bool(false)))
    }

    @Test
    fun `invalid values are reported and block readiness`() {
        val automation = Automation(
            id = "zu-heiss",
            name = "Zu heiss",
            triggers = listOf(Trigger.Manual("x")),
            actions = listOf(ActionStep.Vehicle("climate.target.driver", SignalValue.Num(40.0))),
        )
        val report = CapabilityFilter.evaluate(automation, vehicle)
        assertEquals(listOf("climate.target.driver=40"), report.invalidValues)
        assertFalse(report.runnableAfterUnlock)
    }

    @Test
    fun `automation report flags unknown embedded profiles`() {
        val automation = Automation(
            id = "fehlt",
            name = "Fehlt",
            triggers = listOf(Trigger.Manual("x")),
            actions = listOf(ActionStep.ActivateProfile("gibt-es-nicht")),
        )
        val report = CapabilityFilter.evaluate(automation, vehicle, registry)
        assertEquals(listOf("gibt-es-nicht"), report.unknownProfiles)
        assertFalse(report.runnableAfterUnlock)
    }

    @Test
    fun `validating sink rejects out of range before the vehicle`() {
        val sim = SimulatedVehicle().apply { defineActuator("climate.target.driver", "climate.target.driver") }
        val sink = ValidatingSink(vehicle, sim)

        assertEquals(ActionResult.Applied, sink.apply(ActionStep.Vehicle("climate.target.driver", SignalValue.Num(22.0))))
        val rejected = sink.apply(ActionStep.Vehicle("climate.target.driver", SignalValue.Num(99.0)))
        assertTrue(rejected is ActionResult.Rejected)
        assertEquals(
            SignalValue.Num(22.0),
            sim.snapshot().sample(SignalKey("climate.target.driver"))?.value,
            "abgelehnter Wert darf das Fahrzeug nicht erreichen",
        )
        assertEquals(ActionResult.Unavailable, sink.apply(ActionStep.Vehicle("warp.drive", SignalValue.Bool(true))))
    }
}
