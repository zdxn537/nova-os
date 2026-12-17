package app.nova.bridge

import app.nova.automation.ActionStep
import app.nova.automation.Event
import app.nova.automation.SignalSnapshot

/**
 * Schnittstellen der NØVA Bridge (Machbarkeitsanalyse 6.4).
 *
 * Dieser Teil ist bewusst Android-frei: Die reale Implementierung spricht später die
 * BYD-`autoservice`-Schicht per SDK/ADB an; für Entwicklung und Tests außerhalb des
 * Fahrzeugs genügt der [app.nova.bridge.SimulatedVehicle].
 */

/** Ergebnis einer Fahrzeugaktion, inklusive Readback-Prüfung. */
sealed interface ActionResult {
    data object Applied : ActionResult
    /** Vom Fahrzeug abgelehnt (FAILED/INVALID_VALUE/BUSY) oder Readback wich ab. */
    data class Rejected(val reason: String) : ActionResult
    /** Aktor auf diesem Fahrzeug nicht verfügbar. */
    data object Unavailable : ActionResult
}

/** Ziel für Schreibaktionen. Führt genau einen Schritt aus und prüft das Ergebnis. */
fun interface VehicleActionSink {
    fun apply(step: ActionStep.Vehicle): ActionResult
}

/** Quelle für Fahrzeugzustand und -ereignisse. */
interface VehicleSignalSource {
    fun snapshot(): SignalSnapshot
    fun addEventListener(listener: (Event) -> Unit)
    fun removeEventListener(listener: (Event) -> Unit)
}

/**
 * Prüft jeden Schritt gegen das Fahrzeugprofil, bevor er die eigentliche Senke erreicht.
 * Unbekannte oder nicht verfügbare Aktoren ergeben [ActionResult.Unavailable], Werte außerhalb
 * von Typ/Bereich [ActionResult.Rejected]. Schützt Simulator und reale Bridge gleichermaßen.
 */
class ValidatingSink(
    private val profile: app.nova.automation.VehicleProfile,
    private val delegate: VehicleActionSink,
) : VehicleActionSink {
    override fun apply(step: ActionStep.Vehicle): ActionResult {
        val spec = profile.write(step.actuator)
        if (spec == null || !spec.available) return ActionResult.Unavailable
        if (!spec.accepts(step.value)) return ActionResult.Rejected("value out of range")
        return delegate.apply(step)
    }
}
