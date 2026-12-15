package app.nova.bridge

import app.nova.automation.ActionStep
import app.nova.automation.Event
import app.nova.automation.Quality
import app.nova.automation.Sample
import app.nova.automation.SignalKey
import app.nova.automation.SignalSnapshot
import app.nova.automation.SignalValue

/**
 * Simuliertes Fahrzeug für Entwicklung und Tests außerhalb des Autos (Demo-Modus,
 * Machbarkeitsanalyse 1/17-Abschnitt "außerhalb entwickelbar").
 *
 * Hält einen veränderlichen Signalzustand, liefert Snapshots, nimmt Fahrzeugaktionen
 * entgegen (mit Readback) und meldet Ereignisse. Unterscheidet Aktionen der Automation
 * ([apply]) von manuellen Eingriffen des Nutzers ([userChanges]); letztere lösen
 * "<actuator>.changed"-Ereignisse aus, die die Orchestrierung als manuellen Vorrang wertet.
 */
class SimulatedVehicle(
    private var clockMs: Long = 0,
) : VehicleSignalSource, VehicleActionSink {

    private val state = HashMap<SignalKey, Sample>()
    private val listeners = mutableListOf<(Event) -> Unit>()

    /** Aktoren, die das simulierte Fahrzeug nicht kennt -> apply liefert Unavailable. */
    private val availableActuators = HashSet<String>()

    /** Mappt einen Aktor auf das Signal, das seinen Zustand widerspiegelt (für Readback). */
    private val actuatorSignal = HashMap<String, SignalKey>()

    fun advanceTime(ms: Long) { clockMs += ms }
    fun now(): Long = clockMs

    /** Richtet einen steuerbaren Aktor ein, inkl. Signal, über das sein Zustand gelesen wird. */
    fun defineActuator(actuator: String, stateSignal: String) {
        availableActuators += actuator
        actuatorSignal[actuator] = SignalKey(stateSignal)
    }

    /** Setzt ein Signal direkt (z. B. Außentemperatur) mit Qualität OK. */
    fun setSignal(id: String, value: SignalValue, quality: Quality = Quality.OK) {
        state[SignalKey(id)] = Sample(value, clockMs, quality)
    }

    /** Sendet ein Ereignis (z. B. Zündung an) an alle Listener. */
    fun fireEvent(type: String, value: String? = null) {
        val e = Event(type, value)
        listeners.toList().forEach { it(e) }
    }

    /**
     * Manueller Nutzereingriff: setzt den Signalzustand und meldet "<actuator>.changed".
     * Simuliert eine Bedienung, die NICHT von NØVA kam.
     */
    fun userChanges(actuator: String, value: SignalValue) {
        actuatorSignal[actuator]?.let { state[it] = Sample(value, clockMs, Quality.OK) }
        fireEvent("$actuator.changed", null)
    }

    override fun snapshot(): SignalSnapshot {
        val copy = HashMap(state)
        return SignalSnapshot { key -> copy[key] }
    }

    override fun addEventListener(listener: (Event) -> Unit) { listeners += listener }
    override fun removeEventListener(listener: (Event) -> Unit) { listeners -= listener }

    override fun apply(step: ActionStep.Vehicle): ActionResult {
        if (step.actuator !in availableActuators) return ActionResult.Unavailable
        val signal = actuatorSignal[step.actuator]
        if (signal != null) {
            state[signal] = Sample(step.value, clockMs, Quality.OK)
            // Readback: Zustand entspricht jetzt dem Zielwert.
            val readback = state[signal]?.value
            if (readback != step.value) return ActionResult.Rejected("readback mismatch")
        }
        return ActionResult.Applied
    }
}
