package app.nova.pet

import app.nova.automation.ActionStep
import app.nova.automation.SignalSnapshot
import app.nova.automation.SignalValue
import app.nova.automation.Signals

/**
 * NØVA Pet / Dog Mode: hält das Fahrzeug für ein zurückgelassenes Tier auf Komforttemperatur und
 * warnt, wenn das nicht sicher gewährleistet werden kann (Lastenheft Abschnitt "Pet").
 *
 * Wichtige Einschränkung aus der Machbarkeitsanalyse (6.x): Die Innenraum-Isttemperatur ist über
 * die BYD-Android-Schicht NICHT lesbar. Dog Mode kann die Kabinentemperatur also nicht regeln,
 * sondern nur die Klimaanlage auf einen Zielwert halten und anhand der Außentemperatur und des
 * Fahrzeugzustands beurteilen, wie riskant die Lage ist. Im Zweifel schlägt die Schicht Alarm,
 * statt Sicherheit vorzutäuschen.
 *
 * Die Schicht stellt nichts selbst: [start] und [evaluate] liefern [ActionStep], die die NØVA
 * Bridge ausführt. Solange Dog Mode läuft, werden Klima-An und Zieltemperatur bei jedem Tick neu
 * angefordert, damit ein manueller Eingriff oder ein Timeout die Haltefunktion nicht still beendet.
 */
class PetModeController(private val config: Config = Config()) {

    data class Config(
        val targetTempC: Double = 22.0,
        /** Unterhalb dieser Außentemperatur gilt die Lage als kritisch. */
        val safeOutsideMinC: Double = -5.0,
        /** Oberhalb dieser Außentemperatur gilt die Lage als kritisch. */
        val safeOutsideMaxC: Double = 30.0,
        /** Abstand zur Grenze, ab dem vorgewarnt wird. */
        val warnMarginC: Double = 3.0,
    )

    /** Risikostufe. OK = unauffällig, WARN = beobachten, CRITICAL = Fahrer sofort benachrichtigen. */
    enum class Level { OK, WARN, CRITICAL }

    data class Status(
        val running: Boolean,
        val level: Level,
        /** Menschlich lesbarer Grund für WARN/CRITICAL, sonst null. */
        val reason: String?,
        /** Anzuwendende Fahrzeugschritte (leer, wenn Dog Mode nicht läuft). */
        val actions: List<ActionStep>,
    )

    private var running = false

    /** Ob Dog Mode gerade aktiv ist. */
    val isRunning: Boolean get() = running

    /** Schaltet Dog Mode ein und liefert die Startschritte (Klima an, Zieltemperatur). */
    fun start(): Status {
        running = true
        return Status(running = true, level = Level.OK, reason = null, actions = holdActions())
    }

    /** Schaltet Dog Mode aus. Fordert keine Schritte an – die Klimasteuerung gibt der Fahrer zurück. */
    fun stop(): Status {
        running = false
        return Status(running = false, level = Level.OK, reason = null, actions = emptyList())
    }

    /**
     * Bewertet die aktuelle Lage. Fordert im laufenden Betrieb die Halteschritte erneut an und
     * bestimmt die Risikostufe aus Außentemperatur und Fahrzeugzustand.
     */
    fun evaluate(snapshot: SignalSnapshot): Status {
        if (!running) return Status(false, Level.OK, null, emptyList())

        val (level, reason) = assess(snapshot)
        return Status(running = true, level = level, reason = reason, actions = holdActions())
    }

    private fun holdActions(): List<ActionStep> = listOf(
        ActionStep.Vehicle("climate.power", SignalValue.Bool(true)),
        ActionStep.Vehicle("climate.target.driver", SignalValue.Num(config.targetTempC)),
    )

    private fun assess(snapshot: SignalSnapshot): Pair<Level, String?> {
        // Fahrzeug aus: Klima fällt aus, Kabine driftet ungebremst -> sofort kritisch.
        val power = Signals.text(snapshot, "vehicle.power")
        if (power == "OFF") {
            return Level.CRITICAL to "Fahrzeug ist aus, die Klimaanlage hält nicht mehr."
        }

        val outside = Signals.num(snapshot, "temp.outside")
            ?: return Level.WARN to "Außentemperatur unbekannt, Lage nicht sicher beurteilbar."

        return when {
            outside > config.safeOutsideMaxC ->
                Level.CRITICAL to "Außen ${fmt(outside)} °C: Überhitzungsgefahr, Innenraum nicht messbar."
            outside < config.safeOutsideMinC ->
                Level.CRITICAL to "Außen ${fmt(outside)} °C: Unterkühlungsgefahr, Innenraum nicht messbar."
            outside > config.safeOutsideMaxC - config.warnMarginC ->
                Level.WARN to "Außen ${fmt(outside)} °C: nähert sich dem Hitzelimit."
            outside < config.safeOutsideMinC + config.warnMarginC ->
                Level.WARN to "Außen ${fmt(outside)} °C: nähert sich dem Kältelimit."
            else -> Level.OK to null
        }
    }

    private fun fmt(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}
