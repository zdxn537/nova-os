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
        /** Schritte mit Werten außerhalb von Typ/Bereich des Aktors, z. B. "seat.heat.driver=0". */
        val invalidValues: List<String> = emptyList(),
        /** Eingebettete Komfortprofile, die nicht registriert sind. */
        val unknownProfiles: List<String> = emptyList(),
    ) {
        private val consistent: Boolean
            get() = missingSignals.isEmpty() && invalidValues.isEmpty() && unknownProfiles.isEmpty()

        /** Alle Aktoren vorhanden und bestätigt, keine fehlenden Signale, alle Werte gültig. */
        val readyToEnable: Boolean
            get() = actuators.all { it.status == ActuatorStatus.READY } && consistent

        /** Nur Vorhandensein (UNVERIFIED zählt noch nicht als blockierend). */
        val runnableAfterUnlock: Boolean
            get() = actuators.none { it.status == ActuatorStatus.UNAVAILABLE } && consistent
    }

    /** Bericht zu einem Komfortprofil: fasst Aktorstatus und Auflösungsprobleme zusammen. */
    data class ProfileReport(
        val profileId: String,
        val actuators: List<ActuatorReport>,
        /** Eingebettete Profile, die nicht registriert sind. */
        val unknownProfiles: List<String>,
        /** Profile, die sich selbst einbetten (Zyklus). */
        val cyclicProfiles: List<String>,
        /** Schritte mit Werten außerhalb von Typ/Bereich des Aktors. */
        val invalidValues: List<String> = emptyList(),
    ) {
        val resolvable: Boolean get() = unknownProfiles.isEmpty() && cyclicProfiles.isEmpty() && invalidValues.isEmpty()

        val readyToEnable: Boolean
            get() = resolvable && actuators.all { it.status == ActuatorStatus.READY }

        val runnableAfterUnlock: Boolean
            get() = resolvable && actuators.none { it.status == ActuatorStatus.UNAVAILABLE }
    }

    /**
     * Prüft eine Automation gegen ein [VehicleProfile]. Mit [registry] werden eingebettete
     * Komfortprofile aufgelöst und mitgeprüft; unbekannte Profile werden gemeldet.
     */
    fun evaluate(automation: Automation, profile: VehicleProfile, registry: ProfileRegistry? = null): Report {
        val declared = automation.actions + automation.elseActions
        val resolved = registry?.let { ProfileResolver.resolve(declared, it) }
        val steps = (resolved?.steps ?: declared).filterIsInstance<ActionStep.Vehicle>()
        val actuators = steps
            .map { it.actuator }
            .distinct()
            .map { reportActuator(it, profile) }

        val missingSignals = referencedSignals(automation.conditions)
            .filter { key ->
                val spec = profile.read(key)
                spec == null || !spec.available
            }
            .distinct()

        return Report(
            automation.id,
            actuators,
            missingSignals,
            invalidValues(steps, profile),
            resolved?.unknownProfiles.orEmpty(),
        )
    }

    /** Prüft ein Komfortprofil (rekursiv aufgelöst) gegen ein [VehicleProfile]. */
    fun evaluate(profileId: String, registry: ProfileRegistry, profile: VehicleProfile): ProfileReport {
        val resolved = ProfileResolver.resolveProfile(profileId, registry)
        val steps = resolved.steps.filterIsInstance<ActionStep.Vehicle>()
        val actuators = steps
            .map { it.actuator }
            .distinct()
            .map { reportActuator(it, profile) }
        return ProfileReport(
            profileId,
            actuators,
            resolved.unknownProfiles,
            resolved.cyclicProfiles,
            invalidValues(steps, profile),
        )
    }

    /** Schritte, deren Wert nicht zum Aktor passt (nur für bekannte Aktoren). */
    private fun invalidValues(steps: List<ActionStep.Vehicle>, profile: VehicleProfile): List<String> =
        steps.filter { step -> profile.write(step.actuator)?.accepts(step.value) == false }
            .map { "${it.actuator}=${display(it.value)}" }
            .distinct()

    private fun display(value: SignalValue): String = when (value) {
        is SignalValue.Num -> if (value.value % 1.0 == 0.0) value.value.toLong().toString() else value.value.toString()
        is SignalValue.Bool -> value.value.toString()
        is SignalValue.Enum -> value.value
        is SignalValue.Text -> value.value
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
