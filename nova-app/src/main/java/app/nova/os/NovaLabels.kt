package app.nova.os

import app.nova.automation.AutomationEngine
import app.nova.automation.CapabilityFilter
import app.nova.automation.SignalValue
import app.nova.automation.Trigger
import app.nova.bridge.ActionResult
import app.nova.bridge.ExecutionLog
import app.nova.energy.EnergyHint
import app.nova.energy.EnergyMode
import java.util.Locale

/** Deutsche Anzeigetexte für Engine-Begriffe. Unbekannte Schlüssel erscheinen unverändert. */
object NovaLabels {
    /** Symbol je Automation (Vorlagen-ID); unbekannte bekommen den Funken. */
    fun automationIcon(id: String): Int = when (id) {
        "winterstart" -> R.drawable.ic_snowflake
        "schiebedach" -> R.drawable.ic_sunroof
        "sommerstart" -> R.drawable.ic_sun
        "regenmodus" -> R.drawable.ic_rain
        "persoenlicher-start" -> R.drawable.ic_person
        "nachtfahrt" -> R.drawable.ic_moon
        "fahrzeug-verlassen" -> R.drawable.ic_exit
        "scheibenbeschlag" -> R.drawable.ic_defog
        else -> R.drawable.ic_sparkle
    }

    /** Symbol je Komfortprofil. */
    fun profileIcon(id: String): Int = when (id) {
        "komfort-basis" -> R.drawable.ic_thermometer
        "winter-komfort" -> R.drawable.ic_snowflake
        "sommer-kuehl" -> R.drawable.ic_sun
        "defrost-schnell" -> R.drawable.ic_defog
        "nacht-ambiente" -> R.drawable.ic_moon
        "persoenlich" -> R.drawable.ic_person
        "park" -> R.drawable.ic_car
        else -> R.drawable.ic_tune
    }

    private val actuators = mapOf(
        "sunroof" to "Schiebedach",
        "sunshade" to "Sonnenrollo",
        "seat.heat.driver" to "Sitzheizung Fahrer",
        "seat.heat.passenger" to "Sitzheizung Beifahrer",
        "seat.vent.driver" to "Sitzlüftung Fahrer",
        "seat.vent.passenger" to "Sitzlüftung Beifahrer",
        "wheel.heat" to "Lenkradheizung",
        "climate.power" to "Klimaanlage",
        "climate.mode" to "Klimamodus",
        "climate.target.driver" to "Temperatur Fahrer",
        "climate.fan" to "Gebläse",
        "climate.recirc" to "Umluft",
        "climate.defrost.rear" to "Heckscheibenheizung",
        "climate.windmode" to "Luftverteilung",
        "ambient.brightness" to "Ambiente-Helligkeit",
        "ambient.color" to "Ambiente-Farbe",
        "media.volume" to "Lautstärke",
    )

    fun actuator(key: String): String = actuators[key] ?: key

    /** Symbol je Fahrzeugfunktion. */
    fun actuatorIcon(key: String): Int = when {
        key.startsWith("sunroof") || key.startsWith("sunshade") -> R.drawable.ic_sunroof
        key.startsWith("seat.heat") || key == "wheel.heat" -> R.drawable.ic_thermometer
        key.startsWith("seat.vent") || key == "climate.fan" -> R.drawable.ic_snowflake
        key == "climate.defrost.rear" || key == "climate.windmode" -> R.drawable.ic_defog
        key.startsWith("climate") -> R.drawable.ic_thermometer
        key.startsWith("ambient") -> R.drawable.ic_moon
        key.startsWith("media") -> R.drawable.ic_play
        else -> R.drawable.ic_tune
    }

    fun value(value: SignalValue?, actuator: String? = null): String = when (value) {
        null -> "–"
        is SignalValue.Bool -> if (value.value) "an" else "aus"
        is SignalValue.Num -> {
            val n = value.value
            val text = if (n % 1.0 == 0.0) n.toLong().toString() else String.format(Locale.GERMANY, "%.1f", n)
            if (actuator == "climate.target.driver") "$text °C" else text
        }
        is SignalValue.Enum -> value.value
        is SignalValue.Text -> value.value
    }

    /** Eine Ergebniszeile, z. B. "nach 10 min: Sitzheizung Fahrer → 1  ✓". */
    fun outcome(o: NovaRuntime.StepOutcome): String {
        val prefix = if (o.afterMillis > 0) "nach ${duration(o.afterMillis)}: " else ""
        return "$prefix${actuator(o.actuator)} → ${value(o.value, o.actuator)}  ${result(o.result)}"
    }

    fun duration(millis: Long): String {
        val minutes = millis / 60_000
        return if (minutes >= 1) "$minutes min" else "${millis / 1000} s"
    }

    fun result(result: ActionResult): String = when (result) {
        ActionResult.Applied -> "✓"
        ActionResult.Unavailable -> "nicht verfügbar"
        is ActionResult.Rejected -> "abgelehnt"
    }

    fun trigger(trigger: Trigger?): String = when (trigger) {
        null -> "Ohne Auslöser"
        is Trigger.Manual -> "Schnellzugriff"
        is Trigger.OnEvent -> when (trigger.type to trigger.to) {
            "vehicle.power" to "ON" -> "Bei Zündung an"
            "vehicle.power" to "OFF" -> "Beim Abstellen"
            "rain.detected" to "true" -> "Bei Regen"
            "sun.sunset" to null -> "Bei Sonnenuntergang"
            else -> "Bei ${trigger.type}" + (trigger.to?.let { " = $it" } ?: "")
        }
    }

    fun skip(reason: AutomationEngine.SkipReason): String = when (reason) {
        AutomationEngine.SkipReason.DISABLED -> "deaktiviert"
        AutomationEngine.SkipReason.COOLDOWN -> "Wartezeit läuft"
        AutomationEngine.SkipReason.RATE_LIMIT -> "zu oft ausgeführt"
        AutomationEngine.SkipReason.CONDITION_NOT_MET -> "Bedingung nicht erfüllt"
    }

    /** Ergebnis im Verlauf: Text und Farbe. Grün nur, wenn das Fahrzeug jeden Schritt angenommen hat. */
    fun execution(outcome: ExecutionLog.Outcome): Pair<String, Int> = when (outcome) {
        is ExecutionLog.Outcome.Skipped -> skip(outcome.reason).replaceFirstChar { it.uppercase() } to NovaUi.GRAPHITE
        is ExecutionLog.Outcome.Ran -> {
            val ok = outcome.steps.count { it.ok }
            val total = outcome.steps.size
            val held = outcome.droppedForManual.size + outcome.droppedForConflict.size
            val text = when {
                total == 0 && held == 0 -> "Gelaufen"
                ok == total && held == 0 -> if (total == 1) "1 Schritt" else "$total Schritte"
                ok == total -> "$ok ausgeführt, $held zurückgehalten"
                else -> "$ok von $total ausgeführt"
            }
            text to if (ok == total) (if (held == 0) NovaUi.LEAF else NovaUi.AMBER) else NovaUi.CORAL
        }
    }

    /** Status eines Aktorberichts: Text und Farbe für das Badge. */
    fun readiness(ready: Boolean, runnableAfterUnlock: Boolean): Pair<String, Int> = when {
        ready -> "Bereit" to NovaUi.OK
        runnableAfterUnlock -> "Freischaltung nötig" to NovaUi.WARN
        else -> "Nicht verfügbar" to NovaUi.CRITICAL
    }

    fun actuatorCount(actuators: List<CapabilityFilter.ActuatorReport>): String {
        val n = actuators.map { it.actuator }.distinct().size
        return if (n == 1) "1 Funktion" else "$n Funktionen"
    }

    fun mode(mode: EnergyMode): String = when (mode) {
        EnergyMode.EV -> "Elektrisch"
        EnergyMode.HEV -> "Hybrid"
        EnergyMode.FUEL -> "Verbrenner"
        EnergyMode.FORCE_EV -> "Elektrisch (erzwungen)"
        EnergyMode.KEEP -> "Ladung halten"
        EnergyMode.UNKNOWN -> "Unbekannt"
    }

    fun hint(hint: EnergyHint): String = when (hint) {
        EnergyHint.BATTERY_LOW -> "Batterie niedrig"
        EnergyHint.FUEL_LOW -> "Kraftstoff niedrig"
        EnergyHint.CHARGING -> "Fahrzeug lädt"
        EnergyHint.RANGE_CRITICAL -> "Reichweite kritisch"
    }
}
