package app.nova.energy

import kotlin.math.abs

/**
 * NØVA Energy-Recorder: hält den Verlauf von Ladezustand, Tankfüllung und Reichweiten fest.
 *
 * Ereignisgesteuert, ohne eigene Uhr und ohne Polling: Die Bridge ruft [record] auf, wenn sich
 * ein Energiesignal ändert. Ein Punkt wird nur gespeichert, wenn sich etwas Relevantes getan
 * hat – Modus- oder Ladewechsel, oder mindestens [stepPercent] Unterschied bei Batterie oder
 * Tank – oder wenn sich überhaupt ein Wert geändert hat und seit dem letzten Punkt
 * [minIntervalMs] vergangen sind. So bleibt der Verlauf klein (eine Woche passt in wenige KB).
 *
 * Gespeichert wird als CSV, damit die Daten ohne NØVA lesbar bleiben.
 */
class EnergyRecorder(
    private val minIntervalMs: Long = 5 * MINUTE_MS,
    private val retentionMs: Long = 7 * DAY_MS,
    private val stepPercent: Double = 1.0,
) {
    data class Sample(
        val atMs: Long,
        val socPercent: Double?,
        val fuelPercent: Double?,
        val electricRangeKm: Double?,
        val fuelRangeKm: Double?,
        val mode: EnergyMode,
        val charging: Boolean,
    ) {
        companion object {
            fun of(summary: EnergySummary, atMs: Long) = Sample(
                atMs, summary.socPercent, summary.fuelPercent, summary.electricRangeKm,
                summary.fuelRangeKm, summary.mode, summary.charging,
            )
        }
    }

    private val buffer = ArrayList<Sample>()

    /** Älteste zuerst. */
    val samples: List<Sample> get() = buffer

    /** Speichert den Stand, wenn er sich lohnt. Liefert true, wenn ein Punkt dazukam. */
    fun record(summary: EnergySummary, nowMs: Long): Boolean {
        val sample = Sample.of(summary, nowMs)
        val last = buffer.lastOrNull()
        if (last != null) {
            if (nowMs < last.atMs) return false // Uhr zurückgestellt: nichts überschreiben
            val sameValues = sample.copy(atMs = last.atMs) == last
            if (sameValues) return false
            val significant = sample.mode != last.mode ||
                sample.charging != last.charging ||
                movedBy(sample.socPercent, last.socPercent) ||
                movedBy(sample.fuelPercent, last.fuelPercent)
            if (!significant && nowMs - last.atMs < minIntervalMs) return false
        }
        buffer += sample
        prune(nowMs)
        return true
    }

    /** Verwirft alle Punkte. */
    fun clear() = buffer.clear()

    /** Punkte ab [fromMs] (einschließlich), älteste zuerst. */
    fun since(fromMs: Long): List<Sample> = buffer.filter { it.atMs >= fromMs }

    /** Bilanz eines Zeitraums in Prozentpunkten. Lücken (unbekannte Werte) zählen nicht. */
    data class Totals(
        /** Batterie nachgeladen, egal ob an der Wallbox oder vom Motor. */
        val batteryGained: Double,
        val batteryUsed: Double,
        val fuelUsed: Double,
        /** Zeiträume, in denen das Fahrzeug am Kabel geladen hat. */
        val chargingSpans: List<LongRange>,
    )

    fun totals(fromMs: Long, toMs: Long): Totals {
        val window = buffer.filter { it.atMs in fromMs..toMs }
        var gained = 0.0
        var used = 0.0
        var fuel = 0.0
        val spans = mutableListOf<LongRange>()
        var chargeStart: Long? = null
        for ((a, b) in window.zipWithNext()) {
            val soc = delta(a.socPercent, b.socPercent)
            if (soc > 0) gained += soc else used -= soc
            val f = delta(a.fuelPercent, b.fuelPercent)
            if (f < 0) fuel -= f
        }
        for (s in window) {
            if (s.charging && chargeStart == null) chargeStart = s.atMs
            if (!s.charging && chargeStart != null) {
                spans += chargeStart..s.atMs
                chargeStart = null
            }
        }
        chargeStart?.let { spans += it..toMs }
        return Totals(gained, used, fuel, spans)
    }

    private fun delta(a: Double?, b: Double?): Double = if (a == null || b == null) 0.0 else b - a

    fun toCsv(): String = buildString {
        append(CSV_HEADER).append('\n')
        for (s in buffer) {
            append(s.atMs).append(',')
            append(num(s.socPercent)).append(',')
            append(num(s.fuelPercent)).append(',')
            append(num(s.electricRangeKm)).append(',')
            append(num(s.fuelRangeKm)).append(',')
            append(s.mode.name).append(',')
            append(if (s.charging) 1 else 0).append('\n')
        }
    }

    private fun movedBy(now: Double?, before: Double?): Boolean =
        (now == null) != (before == null) || (now != null && before != null && abs(now - before) >= stepPercent)

    private fun prune(nowMs: Long) {
        val cutoff = nowMs - retentionMs
        val firstKept = buffer.indexOfFirst { it.atMs >= cutoff }
        if (firstKept > 0) buffer.subList(0, firstKept).clear()
    }

    private fun num(value: Double?): String = when {
        value == null -> ""
        value % 1.0 == 0.0 -> value.toLong().toString()
        else -> value.toString()
    }

    /** Nur zum Laden: Punkt ohne Prüfung anhängen. */
    private fun restore(sample: Sample) {
        if (buffer.isEmpty() || sample.atMs >= buffer.last().atMs) buffer += sample
    }

    companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
        const val CSV_HEADER = "time_ms,soc_percent,fuel_percent,range_electric_km,range_fuel_km,mode,charging"

        /** Liest eine gespeicherte CSV. Kaputte Zeilen werden übersprungen, nie geworfen. */
        fun fromCsv(
            csv: String,
            nowMs: Long,
            minIntervalMs: Long = 5 * MINUTE_MS,
            retentionMs: Long = 7 * DAY_MS,
        ): EnergyRecorder {
            val recorder = EnergyRecorder(minIntervalMs, retentionMs)
            for (line in csv.lineSequence()) {
                if (line.isBlank() || line.startsWith("time_ms")) continue
                val cells = line.split(',')
                if (cells.size != 7) continue
                val at = cells[0].toLongOrNull() ?: continue
                recorder.restore(
                    Sample(
                        atMs = at,
                        socPercent = cells[1].toDoubleOrNull(),
                        fuelPercent = cells[2].toDoubleOrNull(),
                        electricRangeKm = cells[3].toDoubleOrNull(),
                        fuelRangeKm = cells[4].toDoubleOrNull(),
                        mode = EnergyMode.from(cells[5]),
                        charging = cells[6] == "1",
                    ),
                )
            }
            recorder.prune(nowMs)
            return recorder
        }
    }
}
