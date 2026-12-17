package app.nova.automation

/**
 * Eigene Komfortprofile des Fahrers: speichern, laden, eindeutige IDs, Prüfung vor dem Sichern.
 * Gleiche Regeln wie bei [UserAutomations]; eigene Profile tragen die Vorsilbe [ID_PREFIX].
 */
object UserProfiles {

    const val ID_PREFIX = UserAutomations.ID_PREFIX

    enum class Problem {
        NAME_MISSING,
        NO_SETTING,
        INVALID_VALUE,
        UNKNOWN_ACTUATOR,
        UNKNOWN_PROFILE,
        /** Das Profil bettet sich über andere Profile selbst ein. */
        CYCLE,
    }

    fun isUser(profile: Profile): Boolean = profile.id.startsWith(ID_PREFIX)

    fun encode(list: List<Profile>): String = list.joinToString(",", "[", "]") { ProfileCodec.encode(it) }

    fun decode(text: String?): List<Profile> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching { ProfileCodec.parseList(text) }.getOrDefault(emptyList()).filter(::isUser)
    }

    fun newId(name: String, existing: Collection<String>): String = UserAutomations.newId(name, existing)

    fun upsert(list: List<Profile>, profile: Profile): List<Profile> {
        val index = list.indexOfFirst { it.id == profile.id }
        return if (index < 0) list + profile else list.toMutableList().also { it[index] = profile }
    }

    /** Prüft ein Profil gegen Fahrzeugprofil und alle übrigen Profile ([others] ohne dieses). */
    fun problems(profile: Profile, vehicle: VehicleProfile, others: List<Profile>): List<Problem> = buildList {
        if (profile.name.isBlank()) add(Problem.NAME_MISSING)
        if (profile.settings.none { it !is ActionStep.Wait }) add(Problem.NO_SETTING)
        val direct = profile.settings.filterIsInstance<ActionStep.Vehicle>()
        if (direct.any { vehicle.write(it.actuator) == null }) add(Problem.UNKNOWN_ACTUATOR)
        if (direct.any { step -> vehicle.write(step.actuator)?.let { !it.accepts(step.value) } == true }) {
            add(Problem.INVALID_VALUE)
        }
        val registry = ProfileRegistry(others.filter { it.id != profile.id } + profile)
        val resolved = ProfileResolver.resolveProfile(profile.id, registry)
        if (resolved.unknownProfiles.isNotEmpty()) add(Problem.UNKNOWN_PROFILE)
        if (resolved.cyclicProfiles.isNotEmpty()) add(Problem.CYCLE)
    }

    /** Wer verwendet dieses Profil? Namen der Automationen und Profile, die es einbetten. */
    fun usedBy(profileId: String, automations: List<Automation>, profiles: List<Profile>): List<String> {
        fun uses(steps: List<ActionStep>) = steps.any { it is ActionStep.ActivateProfile && it.profileId == profileId }
        return automations.filter { uses(it.actions + it.elseActions) }.map { it.name } +
            profiles.filter { it.id != profileId && uses(it.settings) }.map { it.name }
    }
}
