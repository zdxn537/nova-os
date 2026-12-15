package app.nova.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Liest und schreibt Automationen als JSON (Import/Export, Vorlagen, Persistenz).
 *
 * Das Format ist ein bewusst flaches, zweckgebautes DTO – kein direktes Abbild der versiegelten
 * Modelltypen – und wird von Hand gemappt. Das ist robuster als polymorphe Serialisierung und
 * hält die Vorlagen für Menschen lesbar.
 *
 * Beispiel:
 * ```json
 * {
 *   "id": "winterstart", "name": "Winterstart", "priority": 50,
 *   "triggers": [{ "type": "vehicle.power", "to": "ON" }],
 *   "conditions": { "all": [{ "signal": "temp.outside", "op": "LE", "num": 0 }] },
 *   "then": [{ "vehicle": "seat.heat.driver", "num": 3 }, { "wait": 600000 }],
 *   "else": [],
 *   "limits": { "maxRunsPerHour": 2, "cooldownMs": 1800000 }
 * }
 * ```
 */
object AutomationCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = false
    }

    fun parse(text: String): Automation = fromJson(json.parseToJsonElement(text).jsonObject)

    /** Liest entweder ein einzelnes Objekt oder ein Array von Automationen. */
    fun parseList(text: String): List<Automation> {
        val element = json.parseToJsonElement(text)
        return when (element) {
            is JsonArray -> element.map { fromJson(it.jsonObject) }
            is JsonObject -> listOf(fromJson(element))
            else -> error("Unerwartetes JSON: weder Objekt noch Array")
        }
    }

    fun encode(automation: Automation): String = json.encodeToString(JsonObject.serializer(), toJson(automation))

    /** Einzelnen Aktionsschritt lesen – auch von [ProfileCodec] genutzt. */
    fun parseActionStep(e: JsonElement): ActionStep = action(e)

    /** Einzelnen Aktionsschritt schreiben – auch von [ProfileCodec] genutzt. */
    fun actionStepJson(s: ActionStep): JsonObject = actionJson(s)

    // ---- JSON -> Modell ----

    private fun fromJson(o: JsonObject): Automation = Automation(
        id = o.str("id"),
        name = o.str("name"),
        enabled = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
        priority = o["priority"]?.jsonPrimitive?.intOrNull ?: 0,
        triggers = o.arr("triggers").map { trigger(it) },
        conditions = o["conditions"]?.let { condition(it) } ?: Condition.Always,
        actions = (o["then"] ?: o["actions"] ?: JsonArray(emptyList())).jsonArray.map { action(it) },
        elseActions = o["else"]?.jsonArray?.map { action(it) } ?: emptyList(),
        limits = o["limits"]?.jsonObject?.let { l ->
            Limits(
                maxRunsPerHour = l["maxRunsPerHour"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE,
                cooldownMillis = l["cooldownMs"]?.jsonPrimitive?.long ?: 0,
            )
        } ?: Limits(),
    )

    private fun condition(e: JsonElement): Condition {
        val o = e.jsonObject
        o["all"]?.let { return Condition.All(it.jsonArray.map { c -> condition(c) }) }
        o["any"]?.let { return Condition.Any(it.jsonArray.map { c -> condition(c) }) }
        o["not"]?.let { return Condition.Not(condition(it)) }
        if (o.containsKey("always")) return Condition.Always
        return Condition.Compare(
            signal = SignalKey(o.str("signal")),
            op = Op.valueOf(o.str("op")),
            value = value(o),
        )
    }

    private fun trigger(e: JsonElement): Trigger {
        val o = e.jsonObject
        o["manual"]?.let { return Trigger.Manual(it.jsonPrimitive.content) }
        return Trigger.OnEvent(o.str("type"), o["to"]?.jsonPrimitive?.content)
    }

    private fun action(e: JsonElement): ActionStep {
        val o = e.jsonObject
        o["wait"]?.let { return ActionStep.Wait(it.jsonPrimitive.long) }
        o["profile"]?.let { return ActionStep.ActivateProfile(it.jsonPrimitive.content) }
        return ActionStep.Vehicle(o.str("vehicle"), value(o))
    }

    /** Liest genau einen Werttyp aus den Schlüsseln num/bool/text/enum. */
    private fun value(o: JsonObject): SignalValue = when {
        o["num"] != null -> SignalValue.Num(o["num"]!!.jsonPrimitive.double)
        o["bool"] != null -> SignalValue.Bool(o["bool"]!!.jsonPrimitive.boolean)
        o["text"] != null -> SignalValue.Text(o["text"]!!.jsonPrimitive.content)
        o["enum"] != null -> SignalValue.Enum(o["enum"]!!.jsonPrimitive.content)
        else -> error("Kein Wert (num/bool/text/enum) in $o")
    }

    private fun JsonObject.str(key: String): String =
        (this[key] ?: error("Pflichtfeld '$key' fehlt")).jsonPrimitive.content

    private fun JsonObject.arr(key: String): JsonArray =
        (this[key] ?: error("Pflichtfeld '$key' fehlt")).jsonArray

    // ---- Modell -> JSON ----

    private fun toJson(a: Automation): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(a.id))
        put("name", JsonPrimitive(a.name))
        put("enabled", JsonPrimitive(a.enabled))
        put("priority", JsonPrimitive(a.priority))
        put("triggers", buildJsonArray { a.triggers.forEach { add(triggerJson(it)) } })
        put("conditions", conditionJson(a.conditions))
        put("then", buildJsonArray { a.actions.forEach { add(actionJson(it)) } })
        put("else", buildJsonArray { a.elseActions.forEach { add(actionJson(it)) } })
        put(
            "limits",
            buildJsonObject {
                if (a.limits.maxRunsPerHour != Int.MAX_VALUE) {
                    put("maxRunsPerHour", JsonPrimitive(a.limits.maxRunsPerHour))
                }
                if (a.limits.cooldownMillis > 0) put("cooldownMs", JsonPrimitive(a.limits.cooldownMillis))
            },
        )
    }

    private fun conditionJson(c: Condition): JsonObject = when (c) {
        is Condition.Always -> buildJsonObject { put("always", JsonPrimitive(true)) }
        is Condition.All -> buildJsonObject { put("all", buildJsonArray { c.of.forEach { add(conditionJson(it)) } }) }
        is Condition.Any -> buildJsonObject { put("any", buildJsonArray { c.of.forEach { add(conditionJson(it)) } }) }
        is Condition.Not -> buildJsonObject { put("not", conditionJson(c.of)) }
        is Condition.Compare -> buildJsonObject {
            put("signal", JsonPrimitive(c.signal.id))
            put("op", JsonPrimitive(c.op.name))
            putValue(c.value)
        }
    }

    private fun triggerJson(t: Trigger): JsonObject = when (t) {
        is Trigger.OnEvent -> buildJsonObject {
            put("type", JsonPrimitive(t.type))
            t.to?.let { put("to", JsonPrimitive(it)) }
        }
        is Trigger.Manual -> buildJsonObject { put("manual", JsonPrimitive(t.actionId)) }
    }

    private fun actionJson(s: ActionStep): JsonObject = when (s) {
        is ActionStep.Vehicle -> buildJsonObject {
            put("vehicle", JsonPrimitive(s.actuator))
            putValue(s.value)
        }
        is ActionStep.Wait -> buildJsonObject { put("wait", JsonPrimitive(s.millis)) }
        is ActionStep.ActivateProfile -> buildJsonObject { put("profile", JsonPrimitive(s.profileId)) }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putValue(v: SignalValue) {
        when (v) {
            is SignalValue.Num -> put("num", JsonPrimitive(v.value))
            is SignalValue.Bool -> put("bool", JsonPrimitive(v.value))
            is SignalValue.Text -> put("text", JsonPrimitive(v.value))
            is SignalValue.Enum -> put("enum", JsonPrimitive(v.value))
        }
    }
}
