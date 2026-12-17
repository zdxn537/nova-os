package app.nova.os

import app.nova.automation.AutomationEngine
import app.nova.automation.SignalValue
import app.nova.bridge.ActionResult
import app.nova.energy.EnergyMode
import app.nova.pet.PetModeController
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prüft die App-Laufzeit gegen das Fahrzeugprofil des SEAL U und den Simulator. */
class NovaRuntimeTest {

    private fun runtime(): NovaRuntime {
        val file = listOf("../nova/vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.first { it.exists() }
        return NovaRuntime(file.readText())
    }

    @Test
    fun energyShowsBothDrivesOfThePlugInHybrid() {
        val e = runtime().energy()
        assertEquals(68.0, e.socPercent!!, 0.0)
        assertEquals(560.0, e.totalRangeKm!!, 0.0)
        assertEquals(EnergyMode.HEV, e.mode)
        assertFalse(e.charging)
    }

    @Test
    fun healthyDemoCarHasNoEnergyHints() {
        assertTrue(runtime().energyHints().isEmpty())
    }

    @Test
    fun everyTemplateIsRunnableOnceTheCarConfirmsItsFunctions() {
        val rt = runtime()
        for (automation in rt.automations) {
            val report = rt.report(automation)
            assertTrue(automation.id + " " + report, report.unknownProfiles.isEmpty() && report.invalidValues.isEmpty())
        }
        for (profile in rt.profiles.all) {
            assertTrue(profile.id, rt.report(profile).resolvable)
        }
    }

    @Test
    fun winterStartRunsInTheColdAndSummerStartDoesNot() {
        val rt = runtime()
        val winter = rt.test(rt.automations.first { it.id == "winterstart" })
        assertTrue(winter is NovaRuntime.TestOutcome.Ran)
        assertTrue((winter as NovaRuntime.TestOutcome.Ran).steps.all { it.result == ActionResult.Applied })

        val summer = rt.test(rt.automations.first { it.id == "sommerstart" })
        assertEquals(NovaRuntime.TestOutcome.Skipped(AutomationEngine.SkipReason.CONDITION_NOT_MET), summer)
    }

    @Test
    fun personalStartAppliesItsEmbeddedProfile() {
        val rt = runtime()
        val outcome = rt.test(rt.automations.first { it.id == "persoenlicher-start" }) as NovaRuntime.TestOutcome.Ran
        assertTrue(outcome.profiles.contains("persoenlich"))
        assertEquals(SignalValue.Num(21.0), rt.actuatorState("climate.target.driver"))
    }

    @Test
    fun applyingAProfileSetsEveryFunction() {
        val rt = runtime()
        val outcomes = rt.activate(rt.profiles.get("winter-komfort")!!)
        assertTrue(outcomes.isNotEmpty())
        assertTrue(outcomes.all { it.result == ActionResult.Applied })
        assertEquals(SignalValue.Num(22.0), rt.actuatorState("climate.target.driver"))
        assertEquals(SignalValue.Bool(true), rt.actuatorState("climate.power"))
    }

    @Test
    fun ignitionRunsTheColdWeatherAutomationsOnly() {
        val ran = runtime().simulatePowerOn()
        assertTrue(ran.contains("winterstart"))
        assertFalse(ran.contains("sommerstart"))
    }

    @Test
    fun dogModeHoldsClimateAndEscalatesWithTheOutsideTemperature() {
        val rt = runtime()
        rt.petStart()
        assertEquals(SignalValue.Bool(true), rt.actuatorState("climate.power"))
        assertEquals(PetModeController.Level.OK, rt.petStatus().level)

        rt.setOutsideTemp(36.0)
        assertEquals(PetModeController.Level.CRITICAL, rt.petStatus().level)

        rt.petStop()
        assertFalse(rt.petStatus().running)
    }
}
