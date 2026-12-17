package app.nova.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Fahrzeugprofil als Daten (Machbarkeitsanalyse 8.5): welche Signale lesbar und welche Aktoren
 * schreibbar sind, je Modell/Firmware. Nur die für den Fähigkeitsfilter nötige Teilmenge wird
 * geladen; FIDs/Kanäle interessieren erst die Android-Bridge.
 */
data class SignalSpec(
    val key: String,
    val available: Boolean,
    val type: String?,
)

data class WriteSpec(
    val actuator: String,
    val available: Boolean,
    /** Am konkreten Fahrzeug bestätigt? Unbestätigt = erst nach Freischaltassistent nutzbar. */
    val verified: Boolean,
    val experimental: Boolean,
    /** z. B. "stationary": nur bei Stillstand/Fahrstufe P. */
    val guard: String?,
    /** Werttyp laut Profil: "num", "bool" oder "enum"; null = unbekannt, wird nicht geprüft. */
    val type: String? = null,
    /** Zulässiger Bereich für "num" (inklusive Grenzen); null = unbegrenzt. */
    val range: ClosedFloatingPointRange<Double>? = null,
    /** Zulässige Namen für "enum"; null = nicht im Profil hinterlegt. */
    val enumValues: Set<String>? = null,
) {
    /**
     * Prüft, ob [value] zu Typ, Bereich und Werteliste dieses Aktors passt. Ungültige Werte
     * dürfen nie ans Fahrzeug gehen (z. B. Temperatur außerhalb 16–28 °C).
     */
    fun accepts(value: SignalValue): Boolean = when (type) {
        "num" -> value is SignalValue.Num && (range == null || value.value in range)
        "bool" -> value is SignalValue.Bool
        "enum" -> value is SignalValue.Enum && (enumValues == null || value.value in enumValues)
        else -> true
    }
}

data class VehicleProfile(
    val id: String,
    val reads: Map<String, SignalSpec>,
    val writes: Map<String, WriteSpec>,
    /** Lesbarer Name, z. B. "BYD SEAL U DM-i (EU) · DiLink 3.0 · Android 10". */
    val displayName: String = id,
) {
    fun read(key: String): SignalSpec? = reads[key]
    fun write(actuator: String): WriteSpec? = writes[actuator]
}

/** Liest das Profilformat aus den JSON-Dateien in `nova/vehicle-profiles/`. */
object VehicleProfileCodec {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): VehicleProfile {
        val root = json.parseToJsonElement(text).jsonObject
        val id = root["id"]?.jsonPrimitive?.content ?: "unknown"

        val reads = root["reads"]?.jsonObject?.mapValues { (key, value) ->
            val o = value.jsonObject
            SignalSpec(
                key = key,
                available = o["available"]?.jsonPrimitive?.booleanOrNull ?: true,
                type = o["type"]?.jsonPrimitive?.content,
            )
        }.orEmpty()

        val writes = root["writes"]?.jsonObject?.mapValues { (key, value) ->
            val o = value.jsonObject
            val type = o["type"]?.jsonPrimitive?.content
            WriteSpec(
                actuator = key,
                available = o["available"]?.jsonPrimitive?.booleanOrNull ?: true,
                verified = o["verified"]?.jsonPrimitive?.booleanOrNull ?: false,
                experimental = o["experimental"]?.jsonPrimitive?.booleanOrNull ?: false,
                guard = o["guard"]?.jsonPrimitive?.content,
                type = type,
                range = (o["range"] as? JsonArray)?.takeIf { it.size == 2 }?.let { r ->
                    val lo = r[0].jsonPrimitive.doubleOrNull
                    val hi = r[1].jsonPrimitive.doubleOrNull
                    if (lo != null && hi != null) lo..hi else null
                },
                enumValues = if (type == "enum") (o["values"] as? JsonObject)?.keys else null,
            )
        }.orEmpty()

        val displayName = root["displayName"]?.jsonPrimitive?.content ?: id
        return VehicleProfile(id, reads, writes, displayName)
    }
}
