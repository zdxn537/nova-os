package app.nova.automation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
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
)

data class VehicleProfile(
    val id: String,
    val reads: Map<String, SignalSpec>,
    val writes: Map<String, WriteSpec>,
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
            WriteSpec(
                actuator = key,
                available = o["available"]?.jsonPrimitive?.booleanOrNull ?: true,
                verified = o["verified"]?.jsonPrimitive?.booleanOrNull ?: false,
                experimental = o["experimental"]?.jsonPrimitive?.booleanOrNull ?: false,
                guard = o["guard"]?.jsonPrimitive?.content,
            )
        }.orEmpty()

        return VehicleProfile(id, reads, writes)
    }
}
