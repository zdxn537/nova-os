package app.nova.bridge

import app.nova.automation.AutomationEngine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.Json

/**
 * Verlauf der Automationen: was wann gelaufen ist und was das Fahrzeug geantwortet hat.
 *
 * Ein Ringpuffer mit fester Größe; der älteste Eintrag fällt heraus. Abgeschaltete
 * Automationen werden nicht protokolliert, sonst stünde bei jedem Ereignis dieselbe Zeile
 * im Verlauf. Alles andere – gelaufen, Bedingung nicht erfüllt, Sperrzeit – schon, damit
 * der Fahrer nachvollziehen kann, warum etwas (nicht) passiert ist.
 */
class ExecutionLog(private val capacity: Int = DEFAULT_CAPACITY) {

    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    /** Ergebnis eines einzelnen Fahrzeugschritts. */
    data class StepResult(val actuator: String, val value: String, val ok: Boolean, val reason: String? = null)

    sealed interface Outcome {
        data class Ran(
            val branch: AutomationEngine.Branch,
            val steps: List<StepResult>,
            val droppedForManual: List<String> = emptyList(),
            val droppedForConflict: List<String> = emptyList(),
        ) : Outcome {
            /** Alle Schritte vom Fahrzeug angenommen. */
            val succeeded: Boolean get() = steps.all { it.ok }
        }

        data class Skipped(val reason: AutomationEngine.SkipReason) : Outcome
    }

    data class Entry(
        val atMs: Long,
        val automationId: String,
        /** Auslösendes Ereignis, z. B. "vehicle.power=ON". */
        val trigger: String,
        val outcome: Outcome,
    )

    private val buffer = ArrayDeque<Entry>()

    /** Neueste zuerst. */
    val entries: List<Entry> get() = buffer.reversed()

    val size: Int get() = buffer.size

    /** Zählt jede Änderung; zum Speichern nur bei Bedarf. */
    var revision: Long = 0
        private set

    fun add(entry: Entry) {
        if (entry.outcome is Outcome.Skipped && entry.outcome.reason == AutomationEngine.SkipReason.DISABLED) return
        buffer.addLast(entry)
        while (buffer.size > capacity) buffer.removeFirst()
        revision++
    }

    fun clear() {
        buffer.clear()
        revision++
    }

    fun toJson(): String = Json.encodeToString(JsonArray.serializer(), JsonArray(buffer.map(::encode)))

    companion object {
        const val DEFAULT_CAPACITY = 100

        /** Liest einen gespeicherten Verlauf. Unlesbare Einträge werden übersprungen, nie geworfen. */
        fun fromJson(json: String, capacity: Int = DEFAULT_CAPACITY): ExecutionLog {
            val log = ExecutionLog(capacity)
            val array = runCatching { Json.parseToJsonElement(json).jsonArray }.getOrNull() ?: return log
            for (element in array) runCatching { decode(element.jsonObject) }.getOrNull()?.let(log::add)
            return log
        }

        private fun encode(e: Entry): JsonObject = JsonObject(buildMap {
            put("at", JsonPrimitive(e.atMs))
            put("id", JsonPrimitive(e.automationId))
            put("trigger", JsonPrimitive(e.trigger))
            when (val o = e.outcome) {
                is Outcome.Skipped -> put("skipped", JsonPrimitive(o.reason.name))
                is Outcome.Ran -> {
                    put("branch", JsonPrimitive(o.branch.name))
                    put("steps", JsonArray(o.steps.map { s ->
                        JsonObject(buildMap {
                            put("actuator", JsonPrimitive(s.actuator))
                            put("value", JsonPrimitive(s.value))
                            put("ok", JsonPrimitive(s.ok))
                            s.reason?.let { put("reason", JsonPrimitive(it)) }
                        })
                    }))
                    if (o.droppedForManual.isNotEmpty()) put("manual", JsonArray(o.droppedForManual.map(::JsonPrimitive)))
                    if (o.droppedForConflict.isNotEmpty()) put("conflict", JsonArray(o.droppedForConflict.map(::JsonPrimitive)))
                }
            }
        })

        private fun decode(o: JsonObject): Entry {
            val skipped = o["skipped"]?.jsonPrimitive?.contentOrNull
            val outcome = if (skipped != null) {
                Outcome.Skipped(AutomationEngine.SkipReason.valueOf(skipped))
            } else {
                Outcome.Ran(
                    branch = AutomationEngine.Branch.valueOf(o.getValue("branch").jsonPrimitive.content),
                    steps = o["steps"]?.jsonArray.orEmpty().map { s ->
                        val step = s.jsonObject
                        StepResult(
                            actuator = step.getValue("actuator").jsonPrimitive.content,
                            value = step.getValue("value").jsonPrimitive.content,
                            ok = step.getValue("ok").jsonPrimitive.booleanOrNull ?: false,
                            reason = step["reason"]?.jsonPrimitive?.contentOrNull,
                        )
                    },
                    droppedForManual = o["manual"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
                    droppedForConflict = o["conflict"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
                )
            }
            return Entry(
                atMs = o.getValue("at").jsonPrimitive.longOrNull ?: error("at"),
                automationId = o.getValue("id").jsonPrimitive.content,
                trigger = o["trigger"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                outcome = outcome,
            )
        }
    }
}
