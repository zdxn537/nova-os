package app.nova.bridge

import app.nova.automation.ActionStep
import app.nova.automation.AutomationEngine
import app.nova.automation.Event
import app.nova.automation.ManualOverrideRegistry
import app.nova.automation.ProfileRegistry
import app.nova.automation.ProfileResolver

/**
 * Verbindet Fahrzeug (Quelle + Senke) mit der [AutomationEngine]. Reine Orchestrierung,
 * weiterhin Android-frei und testbar.
 *
 * Ablauf je Ereignis:
 *  1. Ein manueller Eingriff "<actuator>.changed" sperrt den Aktor ([ManualOverrideRegistry]).
 *  2. "vehicle.power"=="ON" hebt alle manuellen Sperren auf (neue Fahrt).
 *  3. Snapshot ziehen, Engine entscheiden lassen, jeden gefeuerten Plan auf der Senke ausführen.
 *
 * [WARTEN][ActionStep.Wait] wird an [scheduler] delegiert (Default: sofort weiter), damit
 * die Logik ohne echte Uhr testbar bleibt.
 */
class BridgeOrchestrator(
    private val engine: AutomationEngine,
    private val source: VehicleSignalSource,
    private val sink: VehicleActionSink,
    private val overrides: ManualOverrideRegistry,
    private val clock: () -> Long,
    private val scheduler: (Long, () -> Unit) -> Unit = { _, run -> run() },
    /** Wenn gesetzt, werden [ActionStep.ActivateProfile] in Fahrzeugschritte aufgelöst. */
    private val profiles: ProfileRegistry? = null,
) {
    data class AppliedStep(val automationId: String, val step: ActionStep, val result: ActionResult?)

    private val _log = mutableListOf<AppliedStep>()
    val log: List<AppliedStep> get() = _log

    private val listener: (Event) -> Unit = { handleEvent(it) }

    fun start() = source.addEventListener(listener)
    fun stop() = source.removeEventListener(listener)

    fun handleEvent(event: Event) {
        if (event.type.endsWith(CHANGED_SUFFIX)) {
            overrides.lock(event.type.removeSuffix(CHANGED_SUFFIX))
        }
        if (event.type == "vehicle.power" && event.value == "ON") {
            overrides.unlockAll()
        }

        val snapshot = source.snapshot()
        val decisions = engine.onEvent(event, snapshot, clock())
        for (decision in decisions) {
            if (decision is AutomationEngine.Decision.Fired) {
                executePlan(decision.automationId, decision.plan)
            }
        }
    }

    private fun executePlan(automationId: String, plan: List<ActionStep>) {
        for (step in plan) executeStep(automationId, step)
    }

    private fun executeStep(automationId: String, step: ActionStep) {
        when (step) {
            is ActionStep.Wait -> scheduler(step.millis) { /* Folgeausführung bei Timern */ }
            is ActionStep.Vehicle -> {
                val result = sink.apply(step)
                _log += AppliedStep(automationId, step, result)
            }
            is ActionStep.ActivateProfile -> {
                // Marker protokollieren, dann – falls eine Registry vorhanden ist – entfalten.
                _log += AppliedStep(automationId, step, null)
                val registry = profiles ?: return
                val resolved = ProfileResolver.resolve(listOf(step), registry)
                // resolved.steps enthält nur noch Vehicle/Wait (keine Rekursionsgefahr).
                for (resolvedStep in resolved.steps) executeStep(automationId, resolvedStep)
            }
        }
    }

    private companion object {
        const val CHANGED_SUFFIX = ".changed"
    }
}
