package app.nova.energy

import app.nova.automation.SignalSnapshot
import app.nova.automation.Signals

/**
 * NØVA Energy: leitet aus den Fahrzeugsignalen eine kompakte Energieübersicht und Hinweise ab
 * (Lastenheft Abschnitt "Energy", Machbarkeitsanalyse 8.x).
 *
 * Reine Lese-/Rechenschicht ohne Fahrzeugzugriff und ohne Android. Der SEAL U DM-i ist ein
 * Plug-in-Hybrid: Strom und Kraftstoff bestehen nebeneinander, deshalb werden beide Reichweiten
 * geführt und zu einer Gesamtreichweite summiert. Schreibzugriffe auf den Energiemodus sind am
 * Fahrzeug nicht belegt; diese Schicht empfiehlt nur, sie stellt nichts.
 */

/** Energiemodus des Hybridantriebs (gelesen aus Signal "energy.mode"). */
enum class EnergyMode {
    EV, HEV, FUEL, FORCE_EV, KEEP, UNKNOWN;

    companion object {
        fun from(raw: String?): EnergyMode =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/** Momentaufnahme der Energielage. Nicht lesbare Werte bleiben null. */
data class EnergySummary(
    val socPercent: Double?,
    val fuelPercent: Double?,
    val electricRangeKm: Double?,
    val fuelRangeKm: Double?,
    val mode: EnergyMode,
    val charging: Boolean,
) {
    /** Summe der bekannten Teilreichweiten; null, wenn keine Teilreichweite lesbar ist. */
    val totalRangeKm: Double?
        get() {
            val parts = listOfNotNull(electricRangeKm, fuelRangeKm)
            return if (parts.isEmpty()) null else parts.sum()
        }
}

/** Hinweis an den Fahrer. Reine Information, keine automatische Aktion. */
enum class EnergyHint {
    /** Ladezustand unter der Schwelle. */
    BATTERY_LOW,
    /** Kraftstofffüllstand unter der Schwelle. */
    FUEL_LOW,
    /** Fahrzeug lädt gerade. */
    CHARGING,
    /** Gesamtreichweite kritisch niedrig. */
    RANGE_CRITICAL,
}

object EnergyAdvisor {

    data class Config(
        val lowSocPercent: Double = 15.0,
        val lowFuelPercent: Double = 10.0,
        val criticalRangeKm: Double = 30.0,
    )

    /** Ladezustände, die NICHT als "lädt" gelten. Alles andere (inkl. unbekannt-aber-gesetzt) zählt als Laden. */
    private val notCharging = setOf("IDLE", "NONE", "OFF", "DISCONNECTED", "COMPLETE", "FINISHED")

    fun summarize(snapshot: SignalSnapshot): EnergySummary {
        val chargeState = Signals.text(snapshot, "charging.state")
        return EnergySummary(
            socPercent = Signals.num(snapshot, "battery.soc"),
            fuelPercent = Signals.num(snapshot, "fuel.level"),
            electricRangeKm = Signals.num(snapshot, "range.electric"),
            fuelRangeKm = Signals.num(snapshot, "range.fuel"),
            mode = EnergyMode.from(Signals.text(snapshot, "energy.mode")),
            charging = chargeState != null && chargeState.uppercase() !in notCharging,
        )
    }

    fun hints(summary: EnergySummary, config: Config = Config()): List<EnergyHint> = buildList {
        summary.socPercent?.let { if (it < config.lowSocPercent) add(EnergyHint.BATTERY_LOW) }
        summary.fuelPercent?.let { if (it < config.lowFuelPercent) add(EnergyHint.FUEL_LOW) }
        if (summary.charging) add(EnergyHint.CHARGING)
        summary.totalRangeKm?.let { if (it < config.criticalRangeKm) add(EnergyHint.RANGE_CRITICAL) }
    }

    fun hints(snapshot: SignalSnapshot, config: Config = Config()): List<EnergyHint> =
        hints(summarize(snapshot), config)
}
