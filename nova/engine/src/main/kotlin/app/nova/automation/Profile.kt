package app.nova.automation

/**
 * NØVA Profiles: ein Komfortprofil bündelt mehrere Fahrzeugeinstellungen unter einem Namen
 * (Lastenheft Abschnitt "Profiles"/"Climate", Machbarkeitsanalyse 10.4).
 *
 * Ein Profil ist reine Datenstruktur. Seine [settings] sind dieselben [ActionStep], die auch
 * eine Automation verwendet – damit lässt sich ein Profil im Simulator ausführen und mit dem
 * [CapabilityFilter] gegen ein [VehicleProfile] prüfen, alles ohne Fahrzeug und ohne Android.
 *
 * Profile dürfen über [ActionStep.ActivateProfile] andere Profile einbetten (Komposition:
 * z. B. "winter-komfort" baut auf "komfort-basis" auf). Der [ProfileResolver] löst das zu einer
 * flachen Schrittliste auf und erkennt Zyklen.
 */
data class Profile(
    val id: String,
    val name: String,
    val description: String? = null,
    /** Kennzeichnet ein experimentelles Profil (firmwareabhängig / kann stören). */
    val experimental: Boolean = false,
    /** Schritte in Anwendungsreihenfolge: [ActionStep.Vehicle], [ActionStep.Wait] oder eingebettete Profile. */
    val settings: List<ActionStep>,
)

/** Nachschlagewerk aller bekannten Profile. */
class ProfileRegistry(profiles: List<Profile>) {
    private val byId: Map<String, Profile> = profiles.associateBy { it.id }

    /** Alle Profile in Eingabereihenfolge. */
    val all: List<Profile> = profiles.toList()

    fun get(id: String): Profile? = byId[id]
    operator fun contains(id: String): Boolean = byId.containsKey(id)
}

/**
 * Löst [ActionStep.ActivateProfile] rekursiv in konkrete Fahrzeugschritte auf.
 *
 * Das Ergebnis enthält nur noch [ActionStep.Vehicle] und [ActionStep.Wait] – eingebettete Profile
 * sind entfaltet. Unbekannte Profil-IDs und Zyklen brechen nicht ab, sondern werden gemeldet, damit
 * der Editor sie anzeigen kann.
 */
object ProfileResolver {

    data class Result(
        /** Vollständig aufgelöste Schritte (nur Vehicle/Wait), in Anwendungsreihenfolge. */
        val steps: List<ActionStep>,
        /** Aktivierte Profil-IDs in Entfaltungsreihenfolge (äußere zuerst). */
        val activated: List<String>,
        /** Referenzierte, aber nicht registrierte Profile. */
        val unknownProfiles: List<String>,
        /** Profile, die sich (direkt oder indirekt) selbst einbetten. */
        val cyclicProfiles: List<String>,
    )

    /** Löst eine beliebige Schrittliste auf (z. B. die Aktionen einer Automation). */
    fun resolve(steps: List<ActionStep>, registry: ProfileRegistry): Result {
        val out = mutableListOf<ActionStep>()
        val activated = mutableListOf<String>()
        val unknown = mutableListOf<String>()
        val cyclic = mutableListOf<String>()
        expand(steps, registry, LinkedHashSet(), out, activated, unknown, cyclic)
        return Result(out, activated, unknown.distinct(), cyclic.distinct())
    }

    /** Löst genau ein Profil über seine ID auf. */
    fun resolveProfile(id: String, registry: ProfileRegistry): Result =
        resolve(listOf(ActionStep.ActivateProfile(id)), registry)

    private fun expand(
        steps: List<ActionStep>,
        registry: ProfileRegistry,
        onPath: LinkedHashSet<String>,
        out: MutableList<ActionStep>,
        activated: MutableList<String>,
        unknown: MutableList<String>,
        cyclic: MutableList<String>,
    ) {
        for (step in steps) {
            when (step) {
                is ActionStep.ActivateProfile -> {
                    val id = step.profileId
                    val profile = registry.get(id)
                    when {
                        profile == null -> unknown += id
                        id in onPath -> cyclic += id
                        else -> {
                            activated += id
                            onPath += id
                            expand(profile.settings, registry, onPath, out, activated, unknown, cyclic)
                            onPath -= id
                        }
                    }
                }
                is ActionStep.Vehicle, is ActionStep.Wait -> out += step
            }
        }
    }
}
