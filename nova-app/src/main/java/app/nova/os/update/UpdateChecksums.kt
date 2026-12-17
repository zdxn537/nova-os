package app.nova.os.update

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Liest SHA256SUMS.txt und prüft heruntergeladene Dateien. Nach DiPlay (GPL-3.0). */
object UpdateChecksums {
    private val LINE = Regex("^([0-9a-fA-F]{64})\\s+\\*?([^\\s].*)$")

    fun parse(text: String): Map<String, String> =
        text.lineSequence()
            .mapNotNull { line -> LINE.find(line.trim())?.let { it.groupValues[2].trim() to it.groupValues[1].lowercase() } }
            .toMap()

    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(source: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = source.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(expected: Map<String, String>, fileName: String, actualHex: String): Boolean {
        val wanted = expected[fileName] ?: return false
        return MessageDigest.isEqual(wanted.lowercase().toByteArray(), actualHex.lowercase().toByteArray())
    }
}
