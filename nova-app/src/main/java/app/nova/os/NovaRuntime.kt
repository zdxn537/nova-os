package app.nova.os

import android.content.Context
import app.nova.automation.ActionStep
import app.nova.automation.Automation
import app.nova.automation.AutomationEngine
import app.nova.automation.AutomationTemplates
import app.nova.automation.CapabilityFilter
import app.nova.automation.Event
import app.nova.automation.ManualOverrideRegistry
import app.nova.automation.Profile
import app.nova.automation.ProfileResolver
import app.nova.automation.ProfileTemplates
import app.nova.automation.SignalKey
import app.nova.automation.Signals
import app.nova.automation.SignalValue
import app.nova.automation.Trigger
import app.nova.automation.VehicleProfile
import app.nova.automation.VehicleProfileCodec
import app.nova.bridge.ActionResult
import app.nova.bridge.BridgeOrchestrator
import app.nova.bridge.SimulatedVehicle
import app.nova.bridge.ValidatingSink
import app.nova.energy.EnergyAdvisor
import app.nova.energy.EnergyHint
import app.nova.energy.EnergySummary
import app.nova.pet.PetModeController

/**
 * Laufzeit der NØVA-Engine in der App.
 *
 * Solange die echte NØVA Bridge (BYD autoservice) fehlt, läuft alles gegen ein
 * [SimulatedVehicle] mit Demo-Werten. Die Oberfläche kennzeichnet das sichtbar als
 * "Simulator", damit Demo-Werte nie mit echten Fahrzeugdaten verwechselt werden.
 * Für die reale Bridge wird nur Quelle/Senke ausgetauscht; Engine und Oberflächen bleiben.
 */
class NovaRuntime(profileJson: String) {

    /** Woher die Fahrzeugdaten kommen. Die reale Bridge folgt in der Fahrzeugphase. */
    enum class Backend { SIMULATOR }

    val backend = Backend.SIMULATOR
    val vehicleProfile: VehicleProfile = VehicleProfileCodec.parse(profileJson)
    val vehicle = SimulatedVehicle()
    val automations: List<Automation> = AutomationTemplates.load()
    val profiles = ProfileTemplates.registry()
    val pet = PetModeController()

    /** Jeder Schreibzugriff läuft durch die Profilprüfung (Typ, Bereich, Verfügbarkeit). */
    private val sink = ValidatingSink(vehicleProfile, vehicle)

    private val overrides = ManualOverrideRegistry()
    private val orchestrator = BridgeOrchestrator(
        engine = AutomationEngine(automations, overrides),
        source = vehicle,
        sink = sink,
        overrides = overrides,
        clock = { vehicle.now() },
        profiles = profiles,
    )

    init {
        for ((actuator, spec) in vehicleProfile.writes) {
            if (spec.available) vehicle.defineActuator(actuator, actuator)
        }
        seedDemoValues()
        orchestrator.start()
    }

    /** Ergebnis eines ausgeführten Fahrzeugschritts für die Anzeige. */
    data class StepOutcome(
        val actuator: String,
        val value: SignalValue,
        val result: ActionResult,
        /** Summe der WARTEN-Schritte vor diesem Schritt; der Simulator führt sofort aus. */
        val afterMillis: Long = 0,
    )

    /** Ergebnis eines Automations-Tests im Simulator. */
    sealed interface TestOutcome {
        data class Ran(val steps: List<StepOutcome>, val profiles: List<String>) : TestOutcome
        data class Skipped(val reason: AutomationEngine.SkipReason) : TestOutcome
        data object NoTrigger : TestOutcome
    }

    fun energy(): EnergySummary = EnergyAdvisor.summarize(vehicle.snapshot())

    fun energyHints(): List<EnergyHint> = EnergyAdvisor.hints(energy())

    fun outsideTemp(): Double? = Signals.num(vehicle.snapshot(), "temp.outside")

    fun setOutsideTemp(celsius: Double) = vehicle.setSignal("temp.outside", SignalValue.Num(celsius))

    fun report(automation: Automation): CapabilityFilter.Report =
        CapabilityFilter.evaluate(automation, vehicleProfile, profiles)

    fun report(profile: Profile): CapabilityFilter.ProfileReport =
        CapabilityFilter.evaluate(profile.id, profiles, vehicleProfile)

    /** Aktuellen Zustand eines Aktors aus dem Simulator lesen (für die Anzeige). */
    fun actuatorState(actuator: String): SignalValue? = vehicle.snapshot().sample(SignalKey(actuator))?.value

    /**
     * Testet eine einzelne Automation gegen den aktuellen Simulator-Zustand: löst ihren ersten
     * Auslöser aus, wertet Bedingungen aus und führt den Plan auf dem Simulator aus.
     */
    fun test(automation: Automation): TestOutcome {
        val event = when (val trigger = automation.triggers.firstOrNull()) {
            is Trigger.OnEvent -> Event(trigger.type, trigger.to)
            is Trigger.Manual -> Event(AutomationEngine.MANUAL_EVENT_TYPE, trigger.actionId)
            null -> return TestOutcome.NoTrigger
        }
        val single = AutomationEngine(listOf(automation.copy(enabled = true)))
        val decision = single.onEvent(event, vehicle.snapshot(), vehicle.now()).firstOrNull()
            ?: return TestOutcome.Skipped(AutomationEngine.SkipReason.CONDITION_NOT_MET)
        return when (decision) {
            is AutomationEngine.Decision.Skipped -> TestOutcome.Skipped(decision.reason)
            is AutomationEngine.Decision.Fired -> {
                val resolved = ProfileResolver.resolve(decision.plan, profiles)
                TestOutcome.Ran(applyAll(resolved.steps), resolved.activated)
            }
        }
    }

    /** Komfortprofil sofort anwenden (inklusive eingebetteter Profile). */
    fun activate(profile: Profile): List<StepOutcome> =
        applyAll(ProfileResolver.resolveProfile(profile.id, profiles).steps)

    /** Simuliert "Zündung an" über die volle Orchestrierung; liefert die gelaufenen Automationen. */
    fun simulatePowerOn(): List<String> {
        val before = orchestrator.log.size
        vehicle.setSignal("vehicle.power", SignalValue.Enum("ON"))
        vehicle.fireEvent("vehicle.power", "ON")
        return orchestrator.log.drop(before).map { it.automationId }.distinct()
    }

    fun petStart() = applySteps(pet.start().actions)

    fun petStop() = pet.stop()

    fun petStatus(): PetModeController.Status {
        val status = pet.evaluate(vehicle.snapshot())
        applySteps(status.actions)
        return status
    }

    private fun applySteps(steps: List<ActionStep>) {
        steps.filterIsInstance<ActionStep.Vehicle>().forEach { sink.apply(it) }
    }

    private fun applyAll(steps: List<ActionStep>): List<StepOutcome> {
        var waited = 0L
        val outcomes = mutableListOf<StepOutcome>()
        for (step in steps) {
            when (step) {
                is ActionStep.Wait -> waited += step.millis
                is ActionStep.Vehicle -> outcomes += StepOutcome(step.actuator, step.value, sink.apply(step), waited)
                is ActionStep.ActivateProfile -> Unit // bereits aufgelöst
            }
        }
        return outcomes
    }

    /** Plausible Demo-Werte eines SEAL U DM-i im Winter, Fahrzeug an, nicht ladend. */
    private fun seedDemoValues() {
        vehicle.setSignal("battery.soc", SignalValue.Num(68.0))
        vehicle.setSignal("fuel.level", SignalValue.Num(52.0))
        vehicle.setSignal("range.electric", SignalValue.Num(74.0))
        vehicle.setSignal("range.fuel", SignalValue.Num(486.0))
        vehicle.setSignal("energy.mode", SignalValue.Enum("HEV"))
        vehicle.setSignal("charging.state", SignalValue.Enum("IDLE"))
        vehicle.setSignal("temp.outside", SignalValue.Num(-2.0))
        vehicle.setSignal("vehicle.power", SignalValue.Enum("ON"))
        vehicle.setSignal("vehicle.gear", SignalValue.Enum("P"))
        vehicle.setSignal("speed.current", SignalValue.Num(0.0))
        vehicle.setSignal("climate.power", SignalValue.Bool(false))
        vehicle.setSignal("climate.target.driver", SignalValue.Num(20.0))
    }

    companion object {
        const val PROFILE_ASSET = "seal-u-dmi-dilink3.json"

        @Volatile
        private var instance: NovaRuntime? = null

        @JvmStatic
        fun get(context: Context): NovaRuntime = instance ?: synchronized(this) {
            instance ?: NovaRuntime(
                context.applicationContext.assets.open(PROFILE_ASSET).bufferedReader().use { it.readText() },
            ).also { instance = it }
        }

        /** Nur für Tests: verwirft die Laufzeit, damit jeder Test mit Demo-Werten startet. */
        internal fun resetForTest() {
            instance = null
        }
    }
}
