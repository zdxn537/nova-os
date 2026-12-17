package app.nova.automation

/**
 * Freischaltassistent (Machbarkeitsanalyse, Phase 4): Der Fahrer prüft jede Fahrzeugfunktion
 * einmal im Stand und bestätigt, ob das Fahrzeug reagiert hat. Statt automatischer
 * Schreibtests entscheidet der Mensch.
 *
 * Bestätigt → die Funktion gilt als geprüft (`verified`) und Automationen dürfen sie nutzen.
 * Funktioniert nicht → die Funktion wird abgeschaltet (`available = false`), die Bridge lehnt
 * jeden Schreibzugriff ab. Ohne Eintrag bleibt das Fahrzeugprofil unverändert.
 */
object CapabilityConfirmations {

    enum class Verdict { CONFIRMED, FAILED }

    /** Fahrzeugprofil mit den Urteilen des Fahrers. */
    fun apply(profile: VehicleProfile, verdicts: Map<String, Verdict>): VehicleProfile =
        profile.copy(writes = profile.writes.mapValues { (actuator, spec) ->
            when (verdicts[actuator]) {
                Verdict.CONFIRMED -> spec.copy(verified = true)
                Verdict.FAILED -> spec.copy(available = false)
                null -> spec
            }
        })

    fun encode(verdicts: Map<String, Verdict>): String =
        verdicts.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value.name}" }

    /** Liest gespeicherte Urteile; unbekannte Zeilen werden übersprungen. */
    fun decode(text: String?): Map<String, Verdict> = text.orEmpty().lineSequence()
        .mapNotNull { line ->
            val (key, value) = line.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            Verdict.entries.firstOrNull { it.name == value.trim() }?.let { key.trim() to it }
        }
        .toMap()

    /** Darf die Prüfung jetzt laufen? Funktionen mit Wächter "stationary" nur in P und im Stand. */
    fun mayTest(spec: WriteSpec, snapshot: SignalSnapshot): Boolean {
        if (spec.guard != "stationary") return true
        val gear = Signals.text(snapshot, "vehicle.gear")
        val speed = Signals.num(snapshot, "speed.current")
        return gear == "P" && speed != null && speed < 0.5
    }

    /**
     * Prüfwert: deutlich sichtbar, aber harmlos. Schalter: an. Zahl: eine Stufe über dem
     * Minimum (Temperatur 22 °C). Auswahl: ein Wert, der vom aktuellen abweicht.
     */
    fun testValue(spec: WriteSpec, current: SignalValue?): SignalValue? = when (spec.type) {
        "bool", null -> SignalValue.Bool(current != SignalValue.Bool(true))
        "num" -> {
            val range = spec.range ?: return null
            val wanted = if (spec.actuator == "climate.target.driver") 22.0 else range.start + 1
            val value = wanted.coerceIn(range.start, range.endInclusive)
            SignalValue.Num(if (current == SignalValue.Num(value)) range.start else value)
        }
        "enum" -> spec.enumValues.orEmpty().sorted().map { SignalValue.Enum(it) }.firstOrNull { it != current }
        else -> null
    }
}
