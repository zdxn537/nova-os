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

    private val now = 1_800_000_000_000L

    private fun runtime(store: NovaStore = NovaStore.Memory(), clock: () -> Long = { now }): NovaRuntime {
        val file = listOf("../nova/vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.first { it.exists() }
        return NovaRuntime(file.readText(), store, clock)
    }

    private fun NovaRuntime.enable(vararg ids: String) = ids.forEach { id ->
        assertTrue(id, setEnabled(automations.first { it.id == id }, true))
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
        val rt = runtime()
        rt.enable("winterstart", "sommerstart")
        val ran = rt.simulatePowerOn()
        assertTrue(ran.contains("winterstart"))
        assertFalse(ran.contains("sommerstart"))
    }

    @Test
    fun climateControlStepsAndStaysInsideTheProfileRange() {
        val rt = runtime()
        assertEquals(20.5, rt.adjustClimate(0.5)!!, 0.0)
        assertEquals(SignalValue.Num(20.5), rt.actuatorState("climate.target.driver"))
        repeat(40) { rt.adjustClimate(0.5) }
        assertEquals(28.0, rt.climateTarget()!!, 0.0)
        repeat(60) { rt.adjustClimate(-0.5) }
        assertEquals(16.0, rt.climateTarget()!!, 0.0)
    }

    @Test
    fun ownAutomationsAreCheckedSavedSwitchableAndDeletable() {
        val store = NovaStore.Memory()
        val rt = runtime(store)
        val draft = app.nova.automation.Automation(
            id = rt.newAutomationId("Morgens warm"),
            name = "Morgens warm",
            triggers = listOf(app.nova.automation.Trigger.OnEvent("vehicle.power", "ON")),
            actions = listOf(app.nova.automation.ActionStep.Vehicle("climate.target.driver", SignalValue.Num(35.0))),
        )
        assertEquals(listOf(app.nova.automation.UserAutomations.Problem.INVALID_VALUE), rt.saveAutomation(draft))
        val ok = draft.copy(actions = listOf(app.nova.automation.ActionStep.Vehicle("climate.target.driver", SignalValue.Num(22.5))))
        assertTrue(rt.saveAutomation(ok).isEmpty())
        assertFalse(rt.isEnabled(ok))
        rt.enable(ok.id)
        assertTrue(rt.simulatePowerOn().contains(ok.id))

        val again = runtime(store)
        assertEquals(listOf("Morgens warm"), again.userAutomations.map { it.name })
        assertTrue(again.isEnabled(again.automations.first { it.id == ok.id }))
        again.deleteAutomation(ok.id)
        assertTrue(runtime(store).userAutomations.isEmpty())
        again.deleteAutomation("winterstart") // Vorlagen bleiben
        assertTrue(again.automations.any { it.id == "winterstart" })
    }

    @Test
    fun ownProfilesBuildOnTemplatesAndCannotBeDeletedWhileUsed() {
        val store = NovaStore.Memory()
        val rt = runtime(store)
        val profile = app.nova.automation.Profile(
            id = rt.newProfileId("Langstrecke"),
            name = "Langstrecke",
            settings = listOf(
                app.nova.automation.ActionStep.ActivateProfile("komfort-basis"),
                app.nova.automation.ActionStep.Vehicle("seat.vent.driver", SignalValue.Num(2.0)),
            ),
        )
        assertTrue(rt.saveProfile(profile).isEmpty())
        val steps = rt.activate(rt.profiles.get(profile.id)!!)
        assertTrue(steps.any { it.actuator == "climate.power" } && steps.any { it.actuator == "seat.vent.driver" })

        val automation = app.nova.automation.Automation(
            id = rt.newAutomationId("Fernfahrt"), name = "Fernfahrt",
            triggers = listOf(app.nova.automation.Trigger.Manual("x")),
            actions = listOf(app.nova.automation.ActionStep.ActivateProfile(profile.id)),
        )
        assertTrue(rt.saveAutomation(automation).isEmpty())
        assertFalse(rt.deleteProfile(profile.id))
        assertEquals(listOf("Fernfahrt"), rt.profileUsedBy(profile.id))

        val again = runtime(store)
        assertEquals(listOf("Langstrecke"), again.userProfiles.map { it.name })
        again.deleteAutomation(automation.id)
        assertTrue(again.deleteProfile(profile.id))
        assertTrue(runtime(store).userProfiles.isEmpty())
    }

    @Test
    fun functionCheckSetsAValueRestoresItAndRemembersTheVerdict() {
        val store = NovaStore.Memory()
        val rt = runtime(store)
        val (before, outcome) = rt.testFunction("climate.target.driver")!!
        assertEquals(SignalValue.Num(20.0), before)
        assertEquals(SignalValue.Num(22.0), outcome.value)
        assertEquals(ActionResult.Applied, outcome.result)
        rt.restoreFunction("climate.target.driver", before)
        assertEquals(SignalValue.Num(20.0), rt.actuatorState("climate.target.driver"))

        rt.setVerdict("seat.heat.driver", app.nova.automation.CapabilityConfirmations.Verdict.FAILED)
        val winter = rt.automations.first { it.id == "winterstart" }
        assertFalse(rt.report(winter).runnableAfterUnlock)
        val again = runtime(store)
        assertEquals(app.nova.automation.CapabilityConfirmations.Verdict.FAILED, again.verdicts["seat.heat.driver"])
        assertTrue(again.testFunction("seat.heat.driver") != null) // erneut prüfbar
        again.setVerdict("seat.heat.driver", null)
        assertTrue(runtime(store).verdicts.isEmpty())
    }

    @Test
    fun nothingRunsUntilTheDriverSwitchesItOn() {
        val rt = runtime()
        assertTrue(rt.automations.none { rt.isEnabled(it) })
        assertTrue(rt.simulatePowerOn().isEmpty())
        assertTrue(rt.executions.entries.isEmpty())
    }

    @Test
    fun switchesAndHistorySurviveARestartButStayWithTheSimulator() {
        val store = NovaStore.Memory()
        val first = runtime(store)
        first.enable("winterstart", "sommerstart")
        first.simulatePowerOn()
        val entries = first.executions.entries
        assertEquals(setOf("winterstart", "sommerstart"), entries.map { it.automationId }.toSet())
        assertTrue(entries.first { it.automationId == "sommerstart" }.outcome is app.nova.bridge.ExecutionLog.Outcome.Skipped)

        val second = runtime(store)
        assertTrue(second.isEnabled(second.automations.first { it.id == "winterstart" }))
        assertEquals(entries, second.executions.entries)
        assertTrue(store.files.keys.all { it.startsWith("simulator-") })

        second.setEnabled(second.automations.first { it.id == "winterstart" }, false)
        second.clearHistory()
        val third = runtime(store)
        assertFalse(third.isEnabled(third.automations.first { it.id == "winterstart" }))
        assertTrue(third.executions.entries.isEmpty())
    }

    @Test
    fun simulatorShowsADayOfEnergyHistoryEndingAtTheCurrentValues() {
        val rt = runtime()
        val day = rt.energyLog.since(now - app.nova.energy.EnergyRecorder.DAY_MS)
        assertTrue(day.size > 10)
        assertEquals(68.0, day.last().socPercent!!, 0.5)
        val totals = rt.energyLog.totals(now - app.nova.energy.EnergyRecorder.DAY_MS, now)
        assertEquals(51.0, totals.batteryGained, 1.0)
        assertEquals(24.0, totals.batteryUsed, 1.0)
        assertEquals(1, totals.chargingSpans.size)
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
