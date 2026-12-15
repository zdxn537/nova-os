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

    /** Bericht zu einem Komfortprofil: fasst Aktorstatus und Auflösungsprobleme zusammen. */
    data class ProfileReport(
        val profileId: String,
        val actuators: List<ActuatorReport>,
        /** Eingebettete Profile, die nicht registriert sind. */
        val unknownProfiles: List<String>,
        /** Profile, die sich selbst einbetten (Zyklus). */
        val cyclicProfiles: List<String>,
    ) {
        val resolvable: Boolean get() = unknownProfiles.isEmpty() && cyclicProfiles.isEmpty()

        val readyToEnable: Boolean
            get() = resolvable && actuators.all { it.status == ActuatorStatus.READY }

        val runnableAfterUnlock: Boolean
            get() = resolvable && actuators.none { it.status == ActuatorStatus.UNAVAILABLE }
    }

    fun evaluate(automation: Automation, profile: VehicleProfile): Report {
        val actuators = (automation.actions + automation.elseActions)
            .filterIsInstance<ActionStep.Vehicle>()
            .map { it.actuator }
            .distinct()
            .map { reportActuator(it, profile) }

        val missingSignals = referencedSignals(automation.conditions)
            .filter { key ->
                val spec = profile.read(key)
                spec == null || !spec.available
            }
            .distinct()

        return Report(automation.id, actuators, missingSignals)
    }

    /** Prüft ein Komfortprofil (rekursiv aufgelöst) gegen ein [VehicleProfile]. */
    fun evaluate(profileId: String, registry: ProfileRegistry, profile: VehicleProfile): ProfileReport {
        val resolved = ProfileResolver.resolveProfile(profileId, registry)
        val actuators = resolved.steps
            .filterIsInstance<ActionStep.Vehicle>()
            .map { it.actuator }
            .distinct()
            .map { reportActuator(it, profile) }
        return ProfileReport(profileId, actuators, resolved.unknownProfiles, resolved.cyclicProfiles)
    }

    private fun reportActuator(actuator: String, profile: VehicleProfile): ActuatorReport {
        val spec = profile.write(actuator)
        val status = when {
            spec == null || !spec.available -> ActuatorStatus.UNAVAILABLE
            !spec.verified -> ActuatorStatus.UNVERIFIED
            else -> ActuatorStatus.READY
        }
        return ActuatorReport(actuator, status, spec?.experimental ?: false, spec?.guard)
    }

    private fun referencedSignals(condition: Condition): List<String> = when (condition) {
        is Condition.Always -> emptyList()
        is Condition.Compare -> listOf(condition.signal.id)
        is Condition.Not -> referencedSignals(condition.of)
        is Condition.All -> condition.of.flatMap { referencedSignals(it) }
        is Condition.Any -> condition.of.flatMap { referencedSignals(it) }
    }
}
