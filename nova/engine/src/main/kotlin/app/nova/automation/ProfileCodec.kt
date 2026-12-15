package app.nova.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Liest und schreibt [Profile] als JSON. Flaches, handgemapptes DTO wie bei [AutomationCodec];
 * die Schritte verwenden exakt dasselbe Aktionsformat (vehicle/wait/profile).
 *
 * Beispiel:
 * ```json
 * {
 *   "id": "winter-komfort", "name": "Winter-Komfort",
 *   "description": "Warm und beschlagfrei einsteigen.",
 *   "settings": [
 *     { "profile": "komfort-basis" },
 *     { "vehicle": "seat.heat.driver", "num": 3 },
 *     { "vehicle": "climate.windmode", "enum": "foot" }
 *   ]
 * }
 * ```
 */
object ProfileCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = false
    }

    fun parse(text: String): Profile = fromJson(json.parseToJsonElement(text).jsonObject)

    /** Liest entweder ein einzelnes Profil oder ein Array von Profilen. */
    fun parseList(text: String): List<Profile> {
        return when (val element = json.parseToJsonElement(text)) {
            is JsonArray -> element.map { fromJson(it.jsonObject) }
            is JsonObject -> listOf(fromJson(element))
            else -> error("Unerwartetes JSON: weder Objekt noch Array")
        }
    }

    fun encode(profile: Profile): String = json.encodeToString(JsonObject.serializer(), toJson(profile))

    private fun fromJson(o: JsonObject): Profile = Profile(
        id = o.str("id"),
        name = o.str("name"),
        description = o["description"]?.jsonPrimitive?.content,
        experimental = o["experimental"]?.jsonPrimitive?.booleanOrNull ?: false,
        settings = (o["settings"] ?: JsonArray(emptyList())).jsonArray.map { AutomationCodec.parseActionStep(it) },
    )

    private fun toJson(p: Profile): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(p.id))
        put("name", JsonPrimitive(p.name))
        p.description?.let { put("description", JsonPrimitive(it)) }
        if (p.experimental) put("experimental", JsonPrimitive(true))
        put("settings", buildJsonArray { p.settings.forEach { add(AutomationCodec.actionStepJson(it)) } })
    }

    private fun JsonObject.str(key: String): String =
        (this[key] ?: error("Pflichtfeld '$key' fehlt")).jsonPrimitive.content
}

/**
 * Lädt die mitgelieferten Komfortprofile aus den Ressourcen. Dienen im Editor als Vorlagen
 * und in Tests als Prüffälle.
 */
object ProfileTemplates {

    private const val RESOURCE = "/profiles/profiles.json"

    fun load(): List<Profile> {
        val stream = ProfileTemplates::class.java.getResourceAsStream(RESOURCE)
            ?: error("Profile nicht gefunden: $RESOURCE")
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return ProfileCodec.parseList(text)
    }

    /** Bequemer Zugriff als fertige [ProfileRegistry]. */
    fun registry(): ProfileRegistry = ProfileRegistry(load())
}
