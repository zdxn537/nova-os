package app.nova.os.update

import java.net.URI
import org.json.JSONArray

/** Ein veröffentlichtes Release mit APK und Prüfsummen. */
data class UpdateRelease(
    val tagName: String,
    val apkName: String,
    val apkUrl: String,
    val checksumsUrl: String,
)

/**
 * Wertet die GitHub-Releases-API aus. Akzeptiert nur HTTPS-Downloads von github.com und
 * Dateinamen ohne Pfad. Nach DiPlay (GPL-3.0) common/.../update/UpdateCatalog.kt.
 */
object UpdateCatalog {
    const val CHECKSUMS_FILE = "SHA256SUMS.txt"
    private const val DOWNLOAD_HOST = "github.com"
    private val APK_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk")

    private fun isDownloadUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.host.equals(DOWNLOAD_HOST, ignoreCase = true) &&
            uri.rawUserInfo == null && uri.port == -1
    }

    /** Erstes veröffentlichtes Release (kein Entwurf, keine Vorabversion) mit APK und Prüfsummen. */
    fun parse(json: String): UpdateRelease? {
        val releases = JSONArray(json)
        for (index in 0 until releases.length()) {
            val release = releases.optJSONObject(index) ?: continue
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
            val assets = release.optJSONArray("assets") ?: continue
            var apkName = ""
            var apkUrl = ""
            var checksumsUrl = ""
            for (assetIndex in 0 until assets.length()) {
                val asset = assets.optJSONObject(assetIndex) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (!isDownloadUrl(url)) continue
                if (APK_NAME.matches(name)) {
                    apkName = name
                    apkUrl = url
                }
                if (name.equals(CHECKSUMS_FILE, ignoreCase = true)) checksumsUrl = url
            }
            if (apkUrl.isEmpty() || checksumsUrl.isEmpty()) continue
            return UpdateRelease(release.optString("tag_name"), apkName, apkUrl, checksumsUrl)
        }
        return null
    }
}
