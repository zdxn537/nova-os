package app.nova.os.update

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Ablauf eines Online-Updates: Release suchen, APK laden, Prüfsumme kontrollieren, an den
 * Android-PackageInstaller übergeben. Blockierend; Aufrufer startet es im Hintergrund.
 */
class UpdateManager(private val context: Context) {

    private val userAgent = "NOVA-OS-Updater"

    /** Neueres Release als [installedVersion] oder null, wenn die App aktuell ist. */
    fun findNewer(installedVersion: String): UpdateRelease? {
        val json = UpdateClient.fetchText(UpdateClient.RELEASES_URL, "application/vnd.github+json", userAgent)
        val release = UpdateCatalog.parse(json) ?: return null
        return release.takeIf { UpdateVersion.isNewer(it.tagName, installedVersion) }
    }

    /** Lädt die APK, prüft SHA-256 gegen SHA256SUMS.txt und liefert die geprüfte Datei. */
    fun downloadVerified(release: UpdateRelease, onProgress: (Long, Long?) -> Unit): File {
        val sums = UpdateChecksums.parse(UpdateClient.fetchText(release.checksumsUrl, null, userAgent))
        val target = File(File(context.cacheDir, "updates"), release.apkName)
        UpdateClient.download(release.apkUrl, target, onProgress)
        val actual = UpdateChecksums.sha256Hex(target)
        if (!UpdateChecksums.matches(sums, release.apkName, actual)) {
            target.delete()
            throw IOException("Prüfsumme stimmt nicht – Update verworfen.")
        }
        return target
    }
}
