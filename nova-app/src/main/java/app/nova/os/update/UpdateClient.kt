package app.nova.os.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** HTTP-Zugriffe für Updates mit Zeit- und Größenlimits. Nach DiPlay (GPL-3.0). */
object UpdateClient {
    /** GitHub-Repository mit den NØVA-Releases (Besitzer/Name). */
    const val REPOSITORY = "zdxn537/nova-os"
    const val RELEASES_URL = "https://api.github.com/repos/$REPOSITORY/releases?per_page=5"

    private const val CONNECT_TIMEOUT_MILLIS = 10_000
    private const val READ_TIMEOUT_MILLIS = 30_000
    /** Weit über der APK-Größe; stoppt einen endlosen Datenstrom. */
    const val MAXIMUM_DOWNLOAD_BYTES = 128L * 1024 * 1024
    private const val MAXIMUM_TEXT_BYTES = 4 * 1024 * 1024

    fun fetchText(url: String, accept: String?, userAgent: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.useCaches = false
            accept?.let { connection.setRequestProperty("Accept", it) }
            connection.setRequestProperty("User-Agent", userAgent)
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { readUtf8Limited(url, it) }.orEmpty()
            if (status !in 200..299) throw IOException("Anfrage an $url fehlgeschlagen: $status")
            return body
        } finally {
            connection.disconnect()
        }
    }

    fun download(url: String, destination: File, onProgress: (Long, Long?) -> Unit) {
        destination.parentFile?.mkdirs()
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.useCaches = false
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Download von $url fehlgeschlagen: $status")
            val total = connection.contentLengthLong.takeIf { it > 0 }
            if (total != null && total > MAXIMUM_DOWNLOAD_BYTES) throw IOException("Download zu groß")
            var written = 0L
            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (written > MAXIMUM_DOWNLOAD_BYTES) throw IOException("Download zu groß")
                        onProgress(written, total)
                    }
                }
            }
            if (total != null && written != total) throw IOException("Download unvollständig")
        } catch (failure: Throwable) {
            destination.delete()
            throw failure
        } finally {
            connection.disconnect()
        }
    }

    private fun readUtf8Limited(url: String, stream: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAXIMUM_TEXT_BYTES) throw IOException("Antwort von $url zu groß")
            output.write(buffer, 0, read)
        }
        return output.toString("UTF-8")
    }
}
