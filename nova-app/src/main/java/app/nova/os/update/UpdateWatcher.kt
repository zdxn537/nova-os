package app.nova.os.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.nova.os.BuildInfo
import app.nova.os.NovaSettings
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Sucht im Hintergrund nach einer neueren NØVA-Version, höchstens alle sechs Stunden und nur,
 * wenn der Fahrer das nicht abgeschaltet hat. Lädt nichts herunter: Gefunden wird nur
 * gemerkt, der Startbildschirm zeigt dann einen Hinweis. Fehler (kein Netz) bleiben still.
 */
object UpdateWatcher {

    private val running = AtomicBoolean(false)

    /** Prüft, wenn fällig. [onResult] läuft auf dem Hauptthread mit dem gefundenen Tag oder null. */
    fun checkIfDue(context: Context, nowMs: Long = System.currentTimeMillis(), onResult: (String?) -> Unit) {
        val app = context.applicationContext
        // Unter Robolectric (Tests) nie ins Netz.
        if (android.os.Build.FINGERPRINT == "robolectric") return
        val settings = NovaSettings(app)
        if (!settings.updateCheckDue(nowMs) || !running.compareAndSet(false, true)) return
        Thread {
            val found = runCatching { UpdateManager(app).findNewer(BuildInfo.versionName(app))?.tagName }
            running.set(false)
            if (found.isFailure) return@Thread
            settings.lastUpdateCheckMs = nowMs
            settings.availableUpdate = found.getOrNull()
            Handler(Looper.getMainLooper()).post { onResult(found.getOrNull()) }
        }.apply { isDaemon = true }.start()
    }

    /** Gemerkte neuere Version, oder null. Ist sie inzwischen installiert, wird sie vergessen. */
    fun pending(context: Context): String? {
        val settings = NovaSettings(context)
        val tag = settings.availableUpdate ?: return null
        val installed = BuildInfo.versionName(context)
        return if (UpdateVersion.isNewer(tag, installed)) tag else {
            settings.availableUpdate = null
            null
        }
    }
}
