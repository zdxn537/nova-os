package app.nova.automation

/**
 * Prüft eine Automation gegen ein [VehicleProfile]: Welche Aktionen sind auf diesem Fahrzeug
 * verfügbar, welche sind unbestätigt (brauchen den Freischaltassistenten), welche gar nicht
 * vorhanden? Welche Bedingungssignale fehlen? (Machbarkeitsanalyse 6.4, 10.5)
 *
 * Reine Datenprüfung ohne Fahrzeugzugriff – so lässt sich der Editor außerhalb des Autos
 * sinnvoll befüllen (nicht verfügbare Funktionen ausgegraut, unbestätigte gekennzeichnet).
 */
object CapabilityFilter {

    enum class ActuatorStatus {
        /** Verfügbar und am Fahrzeug bestätigt. */
        READY,
        /** Vorhanden, aber noch nicht am Fahrzeug bestätigt → Freischaltassistent. */
        UNVERIFIED,
        /** Auf diesem Fahrzeug/Firmware nicht vorhanden. */
        UNAVAILABLE,
    }

    data class ActuatorReport(
        val actuator: String,
        val status: ActuatorStatus,
        val experimental: Boolean,
        val guard: String?,
    )

    data class Report(
        val automationId: String,
        val actuators: List<ActuatorReport>,
        /** Bedingungssignale, die das Profil nicht als verfügbar führt. */
        val missingSignals: List<String>,
    ) {
        /** Alle Aktoren vorhanden und bestätigt und keine fehlenden Signale. */
        val readyToEnable: Boolean
            get() = actuators.all { it.status == ActuatorStatus.READY } && missingSignals.isEmpty()

        /** Nur Vorhandensein (UNVERIFIED zählt noch nicht als blockierend). */
        val runnableAfterUnlock: Boolean
            get() = actuators.none { it.status == ActuatorStatus.UNAVAILABLE } && missingSignals.isEmpty()
    }

    fun evaluate(automation: Automation, profile: VehicleProfile): Report {
        val actuators = (automation.actions + automation.elseActions)
            .filterIsInstance<ActionStep.Vehicle>()
            .map { it.actuator }
            .distinct()
            .map { actuator ->
                val spec = profile.write(actuator)
                val status = when {
                    spec == null || !spec.available -> ActuatorStatus.UNAVAILABLE
                    !spec.verified -> ActuatorStatus.UNVERIFIED
                    else -> ActuatorStatus.READY
                }
                ActuatorReport(actuator, status, spec?.experimental ?: false, spec?.guard)
            }

        val missingSignals = referencedSignals(automation.conditions)
            .filter { key ->
                val spec = profile.read(key)
                spec == null || !spec.available
            }
            .distinct()

        return Report(automation.id, actuators, missingSignals)
    }

    private fun referencedSignals(condition: Condition): List<String> = when (condition) {
        is Condition.Always -> emptyList()
        is Condition.Compare -> listOf(condition.signal.id)
        is Condition.Not -> referencedSignals(condition.of)
        is Condition.All -> condition.of.flatMap { referencedSignals(it) }
        is Condition.Any -> condition.of.flatMap { referencedSignals(it) }
    }
}
