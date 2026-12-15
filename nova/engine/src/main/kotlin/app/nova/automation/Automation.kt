package app.nova.automation

/**
 * Datenmodell einer Automation: WENN (Auslöser) / UND (Bedingungen) / DANN (Aktionen) /
 * WARTEN (Verzögerung) / SONST (Alternativaktionen). Entspricht der Spezifikation in
 * Abschnitt 07 des Lastenhefts und Kapitel 10 der Machbarkeitsanalyse.
 *
 * Das Modell ist reine Datenstruktur ohne Android-Bezug, damit es vollständig per
 * Unit-Test und im Simulator prüfbar ist.
 */

/** Auslöser. Ein eintreffendes [Event] wird gegen die Auslöser aller Automationen geprüft. */
sealed interface Trigger {
    /**
     * Fahrzeug-/Systemereignis mit Typ und optionalem Zielwert.
     * Beispiel: type="vehicle.power", to="ON" oder type="carplay", to="CONNECTED".
     */
    data class OnEvent(val type: String, val to: String? = null) : Trigger

    /** Manuelle Auslösung über einen Schnellzugriff/Button. */
    data class Manual(val actionId: String) : Trigger
}

/** Ein konkret eingetroffenes Ereignis, gegen das [Trigger.OnEvent] matcht. */
data class Event(val type: String, val value: String? = null)

/** Vergleichsoperator für [Condition.Compare]. */
enum class Op { LT, LE, GT, GE, EQ, NE }

/**
 * Bedingungsbaum. [Compare] prüft ein Signal, [All]/[Any]/[Not] verknüpfen.
 * Die Auswertung ist dreiwertig (siehe [ConditionEvaluator]): wahr, falsch oder
 * unbekannt, wenn ein benötigtes Signal nicht die Qualität OK hat.
 */
sealed interface Condition {
    data class Compare(val signal: SignalKey, val op: Op, val value: SignalValue) : Condition
    data class All(val of: List<Condition>) : Condition
    data class Any(val of: List<Condition>) : Condition
    data class Not(val of: Condition) : Condition

    /** Immer wahr – für Automationen ohne Bedingung. */
    data object Always : Condition
}

/**
 * Eine ausführbare Aktion. Die Engine erzeugt nur einen Plan aus diesen Schritten;
 * die tatsächliche Ausführung übernimmt später die NØVA Bridge.
 */
sealed interface ActionStep {
    /**
     * Fahrzeugaktion auf einen Aktor. [actuator] ist der logische Name (z. B. "seat.heat.driver"),
     * [value] der Zielwert. Die Engine kennt die FIDs nicht – das ist Sache der Bridge.
     */
    data class Vehicle(val actuator: String, val value: SignalValue) : ActionStep

    /** Verzögerung vor den folgenden Schritten. */
    data class Wait(val millis: Long) : ActionStep

    /** Aktiviert ein Komfortprofil. */
    data class ActivateProfile(val profileId: String) : ActionStep
}

/** Grenzen gegen wiederholte Ausführung (Machbarkeitsanalyse 10.3). */
data class Limits(
    val maxRunsPerHour: Int = Int.MAX_VALUE,
    val cooldownMillis: Long = 0,
)

/** Vollständige Automation. */
data class Automation(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    /** Höhere Zahl gewinnt bei Konflikten um denselben Aktor. */
    val priority: Int = 0,
    val triggers: List<Trigger>,
    val conditions: Condition = Condition.Always,
    val actions: List<ActionStep>,
    val elseActions: List<ActionStep> = emptyList(),
    val limits: Limits = Limits(),
)
