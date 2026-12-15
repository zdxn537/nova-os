package app.nova.automation

/**
 * Kern der NØVA-Automation-Engine.
 *
 * Entwurfsprinzipien (Machbarkeitsanalyse 10.2–10.4):
 *  - Rein, ereignisgesteuert, ohne Android-Bezug: [onEvent] bekommt ein Ereignis, einen
 *    Fahrzeug-Snapshot und die aktuelle Zeit und liefert deterministische [Decision]s.
 *    Die Engine führt nichts aus; sie plant nur. Ausführung macht die NØVA Bridge.
 *  - Sicherheit vor Komfort: Bedingungen mit UNKNOWN (veraltete/ungültige Signale) feuern
 *    nicht in den DANN-Zweig.
 *  - Vorrang manueller Bedienung: Aktionen auf einen vom Nutzer gesperrten Aktor werden
 *    verworfen ([ManualOverrideRegistry]).
 *  - Schutz vor wiederholter Ausführung: [Limits] (maxRunsPerHour, cooldown) über [RunHistory].
 *  - Konflikterkennung: Feuern mehrere Automationen auf denselben Aktor mit unterschiedlichem
 *    Wert, gewinnt die höhere Priorität; die unterlegene Aktion wird verworfen und gemeldet.
 */
class AutomationEngine(
    private val automations: List<Automation>,
    private val manualOverrides: ManualOverrideRegistry = ManualOverrideRegistry(),
    private val history: RunHistory = RunHistory(),
) {

    /** Grund, warum eine ausgelöste Automation nicht lief. */
    enum class SkipReason { DISABLED, COOLDOWN, RATE_LIMIT, CONDITION_NOT_MET }

    /** Welcher Zweig ausgeführt wurde. */
    enum class Branch { THEN, ELSE }

    sealed interface Decision {
        val automationId: String

        data class Fired(
            override val automationId: String,
            val branch: Branch,
            val plan: List<ActionStep>,
            val droppedForManual: List<String> = emptyList(),
            val droppedForConflict: List<String> = emptyList(),
        ) : Decision

        data class Skipped(
            override val automationId: String,
            val reason: SkipReason,
        ) : Decision
    }

    /**
     * Verarbeitet ein Ereignis. Reihenfolge: nach Priorität absteigend. Innerhalb eines
     * Aufrufs reserviert eine früher (höher priorisiert) feuernde Automation ihre Aktoren;
     * spätere, konfligierende Aktionen auf denselben Aktor werden verworfen.
     */
    fun onEvent(event: Event, snapshot: SignalSnapshot, nowMs: Long): List<Decision> {
        val matching = automations
            .filter { it.triggers.any { t -> triggerMatches(t, event) } }
            .sortedByDescending { it.priority }

        val decisions = mutableListOf<Decision>()
        // Aktor -> Wert, den eine bereits akzeptierte, höher priorisierte Automation setzt.
        val claimed = HashMap<String, SignalValue>()

        for (automation in matching) {
            if (!automation.enabled) {
                decisions += Decision.Skipped(automation.id, SkipReason.DISABLED)
                continue
            }
            when (history.check(automation, nowMs)) {
                RunHistory.Verdict.COOLDOWN -> {
                    decisions += Decision.Skipped(automation.id, SkipReason.COOLDOWN); continue
                }
                RunHistory.Verdict.RATE_LIMIT -> {
                    decisions += Decision.Skipped(automation.id, SkipReason.RATE_LIMIT); continue
                }
                RunHistory.Verdict.OK -> {}
            }

            val outcome = ConditionEvaluator.evaluate(automation.conditions, snapshot)
            val branch: Branch
            val steps: List<ActionStep>
            if (outcome == Tri.TRUE) {
                branch = Branch.THEN
                steps = automation.actions
            } else {
                // FALSE oder UNKNOWN -> SONST-Zweig (ggf. leer)
                if (automation.elseActions.isEmpty()) {
                    decisions += Decision.Skipped(automation.id, SkipReason.CONDITION_NOT_MET)
                    continue
                }
                branch = Branch.ELSE
                steps = automation.elseActions
            }

            val droppedManual = mutableListOf<String>()
            val droppedConflict = mutableListOf<String>()
            val plan = mutableListOf<ActionStep>()

            for (step in steps) {
                if (step is ActionStep.Vehicle) {
                    if (manualOverrides.isLocked(step.actuator)) {
                        droppedManual += step.actuator
                        continue
                    }
                    val already = claimed[step.actuator]
                    if (already != null && already != step.value) {
                        droppedConflict += step.actuator
                        continue
                    }
                }
                plan += step
            }

            // Aktoren dieser Automation reservieren (nur die, die im Plan bleiben).
            for (step in plan) {
                if (step is ActionStep.Vehicle) claimed.putIfAbsent(step.actuator, step.value)
            }

            history.record(automation.id, nowMs)
            decisions += Decision.Fired(automation.id, branch, plan, droppedManual, droppedConflict)
        }
        return decisions
    }

    private fun triggerMatches(trigger: Trigger, event: Event): Boolean = when (trigger) {
        is Trigger.OnEvent ->
            trigger.type == event.type && (trigger.to == null || trigger.to == event.value)
        is Trigger.Manual ->
            event.type == MANUAL_EVENT_TYPE && event.value == trigger.actionId
    }

    companion object {
        /** Ereignistyp für manuelle Schnellzugriffe. */
        const val MANUAL_EVENT_TYPE: String = "manual"

        /**
         * Statische Schleifenprüfung für den Editor/Ladezeitpunkt: meldet Aktor-Ketten, bei
         * denen eine Automation einen Aktor setzt, dessen Zustandsereignis eine andere
         * Automation auslöst, die wiederum (direkt oder indirekt) zurück zur ersten führt.
         *
         * Vereinfachtes Modell: Kante A -> B, wenn A einen Aktor setzt, dessen "<actuator>.changed"
         * ein OnEvent-Auslöser von B ist. Liefert true, wenn ein Zyklus existiert.
         */
        fun hasTriggerActionCycle(automations: List<Automation>): Boolean {
            val edges = HashMap<String, MutableSet<String>>()
            for (a in automations) {
                val producedEvents = a.actions.filterIsInstance<ActionStep.Vehicle>()
                    .map { "${it.actuator}.changed" }.toSet()
                for (b in automations) {
                    if (a.id == b.id) continue
                    val consumes = b.triggers.filterIsInstance<Trigger.OnEvent>().map { it.type }.toSet()
                    if (producedEvents.any { it in consumes }) {
                        edges.getOrPut(a.id) { mutableSetOf() } += b.id
                    }
                }
            }
            val state = HashMap<String, Int>() // 0=unbesucht,1=im Stack,2=fertig
            fun dfs(node: String): Boolean {
                state[node] = 1
                for (next in edges[node].orEmpty()) {
                    when (state[next]) {
                        1 -> return true
                        null, 0 -> if (dfs(next)) return true
                    }
                }
                state[node] = 2
                return false
            }
            return automations.any { state[it.id] != 2 && dfs(it.id) }
        }
    }
}
