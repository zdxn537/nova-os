package app.nova.automation

/**
 * Eigene Automationen des Fahrers: speichern, laden, eindeutige IDs, Prüfung vor dem Sichern.
 *
 * Eigene Automationen tragen die ID-Vorsilbe [ID_PREFIX], damit sie nie mit Vorlagen
 * kollidieren. Gespeichert wird als JSON-Liste im Format von [AutomationCodec].
 */
object UserAutomations {

    const val ID_PREFIX = "eigen-"

    /** Was eine Automation am Sichern hindert. */
    enum class Problem {
        NAME_MISSING,
        NO_TRIGGER,
        NO_ACTION,
        /** Wert außerhalb von Typ/Bereich des Aktors laut Fahrzeugprofil. */
        INVALID_VALUE,
        /** Aktor gibt es im Fahrzeugprofil nicht. */
        UNKNOWN_ACTUATOR,
        UNKNOWN_PROFILE,
        /** Die Aktionen lösen über Ereignisse wieder Automationen aus (Endlosschleife). */
        TRIGGER_CYCLE,
    }

    fun isUser(automation: Automation): Boolean = automation.id.startsWith(ID_PREFIX)

    fun encode(list: List<Automation>): String = list.joinToString(",", "[", "]") { AutomationCodec.encode(it) }

    /** Liest gespeicherte eigene Automationen. Kaputte Datei ergibt eine leere Liste, nie einen Absturz. */
    fun decode(text: String?): List<Automation> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching { AutomationCodec.parseList(text) }.getOrDefault(emptyList()).filter(::isUser)
    }

    /** Neue, eindeutige ID aus dem Namen, z. B. "Morgens warm" → "eigen-morgens-warm". */
    fun newId(name: String, existing: Collection<String>): String {
        val slug = name.lowercase()
            .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            .replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "automation" }
        val base = ID_PREFIX + slug
        if (base !in existing) return base
        var n = 2
        while ("$base-$n" in existing) n++
        return "$base-$n"
    }

    /** Ersetzt die Automation mit gleicher ID oder hängt sie an. */
    fun upsert(list: List<Automation>, automation: Automation): List<Automation> {
        val index = list.indexOfFirst { it.id == automation.id }
        return if (index < 0) list + automation else list.toMutableList().also { it[index] = automation }
    }

    /**
     * Prüft eine Automation gegen Fahrzeugprofil und Profilregister. [others] sind alle übrigen
     * Automationen (Vorlagen und eigene), für die Schleifenprüfung.
     */
    fun problems(
        automation: Automation,
        profile: VehicleProfile,
        registry: ProfileRegistry,
        others: List<Automation>,
    ): List<Problem> = buildList {
        if (automation.name.isBlank()) add(Problem.NAME_MISSING)
        if (automation.triggers.isEmpty()) add(Problem.NO_TRIGGER)
        val steps = automation.actions + automation.elseActions
        if (steps.none { it !is ActionStep.Wait }) add(Problem.NO_ACTION)
        val vehicle = steps.filterIsInstance<ActionStep.Vehicle>()
        if (vehicle.any { profile.write(it.actuator) == null }) add(Problem.UNKNOWN_ACTUATOR)
        if (vehicle.any { step -> profile.write(step.actuator)?.let { !it.accepts(step.value) } == true }) {
            add(Problem.INVALID_VALUE)
        }
        if (steps.filterIsInstance<ActionStep.ActivateProfile>().any { registry.get(it.profileId) == null }) {
            add(Problem.UNKNOWN_PROFILE)
        }
        val all = others.filter { it.id != automation.id } + automation
        if (AutomationEngine.hasTriggerActionCycle(all)) add(Problem.TRIGGER_CYCLE)
    }
}
