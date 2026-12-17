package app.nova.os

import android.content.Context
import app.nova.automation.ActionStep
import app.nova.automation.Automation
import app.nova.automation.AutomationEngine
import app.nova.automation.AutomationTemplates
import app.nova.automation.CapabilityConfirmations
import app.nova.automation.CapabilityFilter
import app.nova.automation.Event
import app.nova.automation.ManualOverrideRegistry
import app.nova.automation.Profile
import app.nova.automation.ProfileResolver
import app.nova.automation.ProfileTemplates
import app.nova.automation.RunHistory
import app.nova.automation.SignalKey
import app.nova.automation.Signals
import app.nova.automation.SignalValue
import app.nova.automation.Trigger
import app.nova.automation.UserAutomations
import app.nova.automation.UserProfiles
import app.nova.automation.ProfileRegistry
import app.nova.automation.VehicleProfile
import app.nova.automation.VehicleProfileCodec
import app.nova.bridge.ActionResult
import app.nova.bridge.BridgeOrchestrator
import app.nova.bridge.ExecutionLog
import app.nova.bridge.SimulatedVehicle
import app.nova.bridge.ValidatingSink
import app.nova.energy.EnergyAdvisor
import app.nova.energy.EnergyHint
import app.nova.energy.EnergyMode
import app.nova.energy.EnergyRecorder
import app.nova.energy.EnergySummary
import app.nova.pet.PetModeController
import java.io.File

/**
 * Laufzeit der NØVA-Engine in der App.
 *
 * Solange die echte NØVA Bridge (BYD autoservice) fehlt, läuft alles gegen ein
 * [SimulatedVehicle] mit Demo-Werten. Die Oberfläche kennzeichnet das sichtbar als
 * "Simulator", damit Demo-Werte nie mit echten Fahrzeugdaten verwechselt werden.
 * Für die reale Bridge wird nur Quelle/Senke ausgetauscht; Engine und Oberflächen bleiben.
 */
class NovaRuntime(
    profileJson: String,
    private val store: NovaStore = NovaStore.Memory(),
    /** Wanduhr für Verlauf, Sperrzeiten und Energie-Aufzeichnung. */
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Woher die Fahrzeugdaten kommen. Die reale Bridge folgt in der Fahrzeugphase. */
    enum class Backend { SIMULATOR }

    val backend = Backend.SIMULATOR
    /** Fahrzeugprofil wie ausgeliefert, ohne Prüfergebnisse des Fahrers. */
    val baseProfile: VehicleProfile = VehicleProfileCodec.parse(profileJson)

    /** Urteile aus dem Freischaltassistenten, je Datenquelle. */
    var verdicts: Map<String, CapabilityConfirmations.Verdict> =
        CapabilityConfirmations.decode(store.read(file(VERDICTS_FILE)))
        private set

    /** Fahrzeugprofil mit den Urteilen des Fahrers: bestätigt = geprüft, gescheitert = aus. */
    var vehicleProfile: VehicleProfile = CapabilityConfirmations.apply(baseProfile, verdicts)
        private set
    val vehicle = SimulatedVehicle()
    val templates: List<Automation> = AutomationTemplates.load()

    /** Eigene Automationen des Fahrers. Definitionen gelten für Simulator und Fahrzeug gleich. */
    var userAutomations: List<Automation> = UserAutomations.decode(store.read(USER_AUTOMATIONS_FILE))
        private set

    /** Vorlagen und eigene Automationen. */
    val automations: List<Automation> get() = templates + userAutomations

    val profileTemplates: List<Profile> = ProfileTemplates.load()

    /** Eigene Komfortprofile des Fahrers. */
    var userProfiles: List<Profile> = UserProfiles.decode(store.read(USER_PROFILES_FILE))
        private set

    /** Vorlagen und eigene Komfortprofile. */
    var profiles: ProfileRegistry = ProfileRegistry(profileTemplates + userProfiles)
        private set
    val pet = PetModeController()

    /** Jeder Schreibzugriff läuft durch die Profilprüfung (Typ, Bereich, Verfügbarkeit). */
    private var sink = ValidatingSink(vehicleProfile, vehicle)

    private val overrides = ManualOverrideRegistry()
    private val runHistory = RunHistory()

    /**
     * Eingeschaltete Automationen. Neu ist alles aus: Der Fahrer schaltet jede Automation
     * bewusst ein. Der Zustand gilt je Datenquelle, damit Schalter aus dem Simulator nie
     * im echten Fahrzeug wirken.
     */
    private val enabledIds: MutableSet<String> = store.read(file(ENABLED_FILE)).orEmpty()
        .lineSequence().map { it.trim() }.filter { id -> automations.any { it.id == id } }.toMutableSet()

    /** Was die Automationen getan haben, neueste zuerst. */
    val executions: ExecutionLog = store.read(file(HISTORY_FILE))?.let { ExecutionLog.fromJson(it) } ?: ExecutionLog()

    /** Verlauf von Batterie, Tank und Reichweite. */
    val energyLog: EnergyRecorder = store.read(file(ENERGY_FILE))?.let { EnergyRecorder.fromCsv(it, clock()) } ?: EnergyRecorder()

    private var orchestrator = buildOrchestrator()

    init {
        for ((actuator, spec) in baseProfile.writes) {
            if (spec.available) vehicle.defineActuator(actuator, actuator)
        }
        seedDemoValues()
        if (backend == Backend.SIMULATOR && energyLog.since(clock() - EnergyRecorder.DAY_MS).size < 2) seedDemoEnergy()
        recordEnergy()
        vehicle.addEventListener(::onVehicleEvent)
    }

    /** Jedes Fahrzeugereignis: Automationen entscheiden lassen, dann Verlauf und Energie sichern. */
    private fun onVehicleEvent(event: Event) {
        val before = executions.revision
        orchestrator.handleEvent(event)
        if (executions.revision != before) store.write(file(HISTORY_FILE), executions.toJson())
        recordEnergy()
    }

    private fun recordEnergy() {
        if (energyLog.record(energy(), clock())) store.write(file(ENERGY_FILE), energyLog.toCsv())
    }

    private fun buildOrchestrator() = BridgeOrchestrator(
        engine = AutomationEngine(automations.map { it.copy(enabled = it.id in enabledIds) }, overrides, runHistory),
        source = vehicle,
        sink = sink,
        overrides = overrides,
        clock = clock,
        profiles = profiles,
        executions = executions,
    )

    private fun file(name: String) = backend.name.lowercase() + "-" + name

    /** Dateiname der Energie-Aufzeichnung im Datenordner. */
    val energyFileName: String get() = file(ENERGY_FILE)

    fun isEnabled(automation: Automation): Boolean = automation.id in enabledIds

    fun isUserAutomation(automation: Automation): Boolean = UserAutomations.isUser(automation)

    fun newAutomationId(name: String): String = UserAutomations.newId(name, automations.map { it.id })

    fun automationProblems(automation: Automation): List<UserAutomations.Problem> =
        UserAutomations.problems(automation, vehicleProfile, profiles, automations)

    /**
     * Sichert eine eigene Automation, wenn sie geprüft in Ordnung ist. Liefert die Gründe,
     * warum nicht; leer heißt gesichert. Eine neue Automation ist aus, bis der Fahrer sie
     * einschaltet.
     */
    fun saveAutomation(automation: Automation): List<UserAutomations.Problem> {
        require(UserAutomations.isUser(automation)) { "nur eigene Automationen" }
        val problems = automationProblems(automation)
        if (problems.isNotEmpty()) return problems
        userAutomations = UserAutomations.upsert(userAutomations, automation)
        store.write(USER_AUTOMATIONS_FILE, UserAutomations.encode(userAutomations))
        orchestrator = buildOrchestrator()
        return emptyList()
    }

    fun isUserProfile(profile: Profile): Boolean = UserProfiles.isUser(profile)

    fun newProfileId(name: String): String = UserProfiles.newId(name, profiles.all.map { it.id } + automations.map { it.id })

    /** Sichert ein eigenes Komfortprofil, wenn es geprüft in Ordnung ist; liefert sonst die Gründe. */
    fun saveProfile(profile: Profile): List<UserProfiles.Problem> {
        require(UserProfiles.isUser(profile)) { "nur eigene Profile" }
        val problems = UserProfiles.problems(profile, vehicleProfile, profiles.all)
        if (problems.isNotEmpty()) return problems
        userProfiles = UserProfiles.upsert(userProfiles, profile)
        persistProfiles()
        return emptyList()
    }

    /** Namen der Automationen und Profile, die dieses Profil verwenden. */
    fun profileUsedBy(id: String): List<String> = UserProfiles.usedBy(id, automations, profiles.all)

    /** Löscht ein eigenes Profil, wenn nichts es mehr verwendet. Liefert false, wenn es noch gebraucht wird. */
    fun deleteProfile(id: String): Boolean {
        if (!id.startsWith(UserProfiles.ID_PREFIX)) return false
        if (profileUsedBy(id).isNotEmpty()) return false
        userProfiles = userProfiles.filter { it.id != id }
        persistProfiles()
        return true
    }

    private fun persistProfiles() {
        store.write(USER_PROFILES_FILE, UserProfiles.encode(userProfiles))
        profiles = ProfileRegistry(profileTemplates + userProfiles)
        orchestrator = buildOrchestrator()
    }

    fun deleteAutomation(id: String) {
        if (!id.startsWith(UserAutomations.ID_PREFIX)) return
        userAutomations = userAutomations.filter { it.id != id }
        store.write(USER_AUTOMATIONS_FILE, UserAutomations.encode(userAutomations))
        if (enabledIds.remove(id)) store.write(file(ENABLED_FILE), enabledIds.sorted().joinToString("\n"))
        orchestrator = buildOrchestrator()
    }

    /**
     * Darf die Automation eingeschaltet werden? Im Fahrzeug nur, wenn jede Funktion bestätigt
     * ist. Im Simulator reicht, dass sie nach der Freischaltung laufen würde.
     */
    fun canEnable(automation: Automation): Boolean {
        val report = report(automation)
        return report.readyToEnable || (backend == Backend.SIMULATOR && report.runnableAfterUnlock)
    }

    /** Schaltet eine Automation ein oder aus. Liefert false, wenn das Einschalten nicht erlaubt ist. */
    fun setEnabled(automation: Automation, enabled: Boolean): Boolean {
        if (enabled && !canEnable(automation)) return false
        val changed = if (enabled) enabledIds.add(automation.id) else enabledIds.remove(automation.id)
        if (changed) {
            store.write(file(ENABLED_FILE), enabledIds.sorted().joinToString("\n"))
            orchestrator = buildOrchestrator()
        }
        return true
    }

    /** Darf diese Funktion jetzt geprüft werden (Wächter wie "nur im Stand")? */
    fun mayTest(actuator: String): Boolean =
        baseProfile.write(actuator)?.let { CapabilityConfirmations.mayTest(it, vehicle.snapshot()) } ?: false

    /**
     * Prüfung einer Funktion: setzt einen gut sichtbaren, gültigen Wert. Liefert den alten
     * Wert zum Zurücksetzen und das Ergebnis der Bridge. Geprüft wird gegen das Profil ohne
     * frühere Urteile, damit eine als gescheitert markierte Funktion erneut prüfbar ist.
     */
    fun testFunction(actuator: String): Pair<SignalValue?, StepOutcome>? {
        val spec = baseProfile.write(actuator) ?: return null
        if (!spec.available || !mayTest(actuator)) return null
        val before = actuatorState(actuator)
        val value = CapabilityConfirmations.testValue(spec, before) ?: return null
        val result = ValidatingSink(baseProfile, vehicle).apply(ActionStep.Vehicle(actuator, value))
        return before to StepOutcome(actuator, value, result)
    }

    /** Stellt nach der Prüfung den alten Wert wieder her, wenn er bekannt ist. */
    fun restoreFunction(actuator: String, before: SignalValue?) {
        if (before != null) ValidatingSink(baseProfile, vehicle).apply(ActionStep.Vehicle(actuator, before))
    }

    /** Merkt das Urteil des Fahrers; null löscht es wieder. */
    fun setVerdict(actuator: String, verdict: CapabilityConfirmations.Verdict?) {
        verdicts = if (verdict == null) verdicts - actuator else verdicts + (actuator to verdict)
        store.write(file(VERDICTS_FILE), CapabilityConfirmations.encode(verdicts))
        vehicleProfile = CapabilityConfirmations.apply(baseProfile, verdicts)
        sink = ValidatingSink(vehicleProfile, vehicle)
        orchestrator = buildOrchestrator()
    }

    /** Löscht Verlauf und Energieaufzeichnung. Eigene Automationen, Profile und Prüfungen bleiben. */
    fun clearRecordedData() {
        clearHistory()
        energyLog.clear()
        store.write(file(ENERGY_FILE), energyLog.toCsv())
        recordEnergy()
    }

    fun clearHistory() {
        executions.clear()
        store.write(file(HISTORY_FILE), executions.toJson())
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

    /** Wunschtemperatur Fahrer in °C, null wenn unbekannt. */
    fun climateTarget(): Double? = (actuatorState(CLIMATE_TARGET) as? SignalValue.Num)?.value

    /**
     * Wunschtemperatur um [delta] ändern, begrenzt auf den Bereich aus dem Fahrzeugprofil.
     * Läuft wie jeder Schreibzugriff durch die Profilprüfung. Liefert die neue Temperatur.
     */
    fun adjustClimate(delta: Double): Double? {
        val current = climateTarget() ?: return null
        val range = vehicleProfile.write(CLIMATE_TARGET)?.range
        val next = (current + delta).let { if (range != null) it.coerceIn(range.start, range.endInclusive) else it }
        val result = sink.apply(ActionStep.Vehicle(CLIMATE_TARGET, SignalValue.Num(next)))
        return if (result == ActionResult.Applied) next else current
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

    /**
     * Demo-Verlauf der letzten 24 Stunden für den Simulator: nachts an der Wallbox geladen,
     * morgens elektrisch zur Arbeit, nachmittags hybrid zurück. Endet genau bei den
     * Demo-Werten aus [seedDemoValues]. Nur im Simulator, nie im Fahrzeug.
     */
    private fun seedDemoEnergy() {
        data class Key(val hoursAgo: Double, val soc: Double, val fuel: Double, val mode: EnergyMode, val charging: Boolean)
        val keys = listOf(
            Key(24.0, 41.0, 54.0, EnergyMode.HEV, true),
            Key(19.0, 92.0, 54.0, EnergyMode.EV, false),
            Key(14.0, 92.0, 54.0, EnergyMode.EV, false),
            Key(13.0, 80.0, 54.0, EnergyMode.HEV, false),
            Key(8.0, 80.0, 54.0, EnergyMode.HEV, false),
            Key(7.0, 72.0, 53.0, EnergyMode.HEV, false),
            Key(3.0, 72.0, 53.0, EnergyMode.HEV, false),
            Key(2.5, 68.0, 52.0, EnergyMode.HEV, false),
            Key(0.0, 68.0, 52.0, EnergyMode.HEV, false),
        )
        val now = clock()
        val step = 10 * EnergyRecorder.MINUTE_MS
        for ((from, to) in keys.zipWithNext()) {
            val start = now - (from.hoursAgo * EnergyRecorder.HOUR_MS).toLong()
            val end = now - (to.hoursAgo * EnergyRecorder.HOUR_MS).toLong()
            var t = start
            while (t < end) {
                val f = (t - start).toDouble() / (end - start)
                val soc = from.soc + (to.soc - from.soc) * f
                val fuel = from.fuel + (to.fuel - from.fuel) * f
                energyLog.record(EnergySummary(soc, fuel, soc * 74.0 / 68.0, fuel * 486.0 / 52.0, from.mode, from.charging), t)
                t += step
            }
        }
        store.write(file(ENERGY_FILE), energyLog.toCsv())
    }

    companion object {
        const val PROFILE_ASSET = "seal-u-dmi-dilink3.json"
        private const val CLIMATE_TARGET = "climate.target.driver"
        private const val ENABLED_FILE = "automations.txt"
        private const val USER_AUTOMATIONS_FILE = "user-automations.json"
        private const val USER_PROFILES_FILE = "user-profiles.json"
        private const val VERDICTS_FILE = "capabilities.txt"
        private const val HISTORY_FILE = "history.json"
        private const val ENERGY_FILE = "energy.csv"

        @Volatile
        private var instance: NovaRuntime? = null

        @JvmStatic
        fun get(context: Context): NovaRuntime = instance ?: synchronized(this) {
            instance ?: NovaRuntime(
                context.applicationContext.assets.open(PROFILE_ASSET).bufferedReader().use { it.readText() },
                testStore ?: NovaStore.Files(dataDir(context)),
            ).also { instance = it }
        }

        /** Nur für Tests: Speicher im Arbeitsspeicher statt auf der Platte. */
        @Volatile
        private var testStore: NovaStore? = null

        /**
         * Ordner für Verlauf und Energiedaten. Der app-eigene Bereich auf dem gemeinsamen
         * Speicher braucht keine Berechtigung und ist per ADB lesbar
         * (`/sdcard/Android/data/app.nova.os/files`).
         */
        @JvmStatic
        fun dataDir(context: Context): File = context.getExternalFilesDir(null) ?: context.filesDir

        /**
         * Nur für Tests: verwirft die Laufzeit, damit jeder Test mit Demo-Werten und leerem
         * Speicher startet. Schreibt nichts auf die Platte.
         */
        internal fun resetForTest() {
            instance = null
            testStore = NovaStore.Memory()
        }
    }
}
