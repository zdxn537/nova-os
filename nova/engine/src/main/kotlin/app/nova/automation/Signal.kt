package app.nova.automation

/**
 * Fahrzeugsignale und ihr Qualitätszustand.
 *
 * Die Engine wertet Bedingungen ausschließlich gegen einen [SignalSnapshot] aus.
 * Jeder Wert trägt einen Zeitstempel und eine [Quality]. Automationen reagieren nur
 * auf Werte der Qualität [Quality.OK] – veraltete oder ungültige Werte gelten als
 * „nicht erfüllt“ (siehe Machbarkeitsanalyse 6.4 / 10.3).
 */

/** Stabiler Bezeichner eines Fahrzeugsignals, z. B. "temp.outside" oder "vehicle.gear". */
@JvmInline
value class SignalKey(val id: String)

/** Qualität eines Signalwerts zum Abfragezeitpunkt. */
enum class Quality {
    /** Frischer, plausibler Wert. Nur dieser Zustand erfüllt Bedingungen. */
    OK,
    /** Wert vorhanden, aber zu alt (Cache über Verfallszeit). */
    STALE,
    /** Wert außerhalb des plausiblen Bereichs oder vom Fahrzeug als ungültig gemeldet. */
    INVALID,
    /** Signal auf diesem Fahrzeug/Firmware nicht verfügbar. */
    UNAVAILABLE,
}

/** Typisierter Signalwert. Vergleiche (<, <=, >, >=) gelten nur für [Num]. */
sealed interface SignalValue {
    data class Num(val value: Double) : SignalValue
    data class Bool(val value: Boolean) : SignalValue
    data class Text(val value: String) : SignalValue
    /** Aufzählungswert, z. B. Gang "P" oder Energiemodus "EV". */
    data class Enum(val value: String) : SignalValue
}

/** Kurze, stabile Textform eines Werts für Berichte und Verlauf: 23, 22.5, true, ON. */
fun SignalValue.display(): String = when (this) {
    is SignalValue.Num -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    is SignalValue.Bool -> value.toString()
    is SignalValue.Enum -> value
    is SignalValue.Text -> value
}

/** Ein Messpunkt: Wert, Erfassungszeit (ms seit Epoche) und Qualität. */
data class Sample(
    val value: SignalValue?,
    val timestampMs: Long,
    val quality: Quality,
)

/** Lesezugriff auf den aktuellen Fahrzeugzustand. Reine Abfrage, keine Seiteneffekte. */
fun interface SignalSnapshot {
    /** Liefert den letzten bekannten [Sample] oder null, wenn das Signal nie gesehen wurde. */
    fun sample(key: SignalKey): Sample?
}

/** Einfacher, unveränderlicher Snapshot aus einer Map – für Tests und den Simulator. */
class MapSignalSnapshot(private val samples: Map<SignalKey, Sample>) : SignalSnapshot {
    override fun sample(key: SignalKey): Sample? = samples[key]

    companion object {
        /** Bequemer Aufbau: Schlüssel-String zu (Wert, Qualität) bei einheitlichem Zeitstempel. */
        fun of(timestampMs: Long, vararg entries: Pair<String, SignalValue>): MapSignalSnapshot =
            MapSignalSnapshot(
                entries.associate { (id, v) ->
                    SignalKey(id) to Sample(v, timestampMs, Quality.OK)
                },
            )
    }
}
