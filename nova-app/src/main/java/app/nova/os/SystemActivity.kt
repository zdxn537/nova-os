package app.nova.os

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import app.nova.os.update.UpdateInstaller
import app.nova.os.update.UpdateManager
import app.nova.os.update.UpdateRelease

/** System: Version, Fahrzeug, Datenquelle, CarPlay-Anmeldung und Online-Update. */
class SystemActivity : Activity() {

    private lateinit var updateStatus: TextView
    private lateinit var updateButton: LinearLayout
    private var pending: UpdateRelease? = null
    @Volatile private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "System")
        val runtime = NovaRuntime.get(this)

        val info = NovaUi.section(this)
        info.addView(NovaUi.row(this, R.drawable.ic_chip, "NØVA", "Version ${BuildInfo.versionName(this)}"))
        info.addView(NovaUi.hairline(this))
        info.addView(NovaUi.row(this, R.drawable.ic_car, "Fahrzeug", runtime.vehicleProfile.displayName.substringBefore(" · ")))
        info.addView(NovaUi.hairline(this))
        info.addView(NovaUi.row(this, R.drawable.ic_road, "Fahrzeugdaten", "Simulator", NovaUi.AMBER))
        info.addView(NovaUi.hairline(this))
        val confirmed = runtime.verdicts.count { it.value == app.nova.automation.CapabilityConfirmations.Verdict.CONFIRMED }
        info.addView(NovaForms.choiceRow(this, R.drawable.ic_tune, "Fahrzeugfunktionen", "$confirmed bestätigt") {
            startActivity(android.content.Intent(this, FunctionsActivity::class.java))
        })
        content.addView(info)

        val auth = NovaUi.section(this, "CarPlay-Anmeldung")
        val authRow = NovaUi.row(this, R.drawable.ic_key, "Aktiv", label(NovaAuthConfig.getBackend(this)))
        auth.addView(authRow)
        auth.addView(NovaUi.text(this, "Firmware nutzt die Kennung des Head-Units. MFi-Chip nutzt einen Echtheitschip am USB. Gilt ab der nächsten Verbindung.", 15f, NovaUi.GRAPHITE))
        auth.addView(NovaUi.button(this, "Wechseln", iconRes = R.drawable.ic_key) {
            val next = if (NovaAuthConfig.getBackend(this) == NovaAuthConfig.Backend.LOCAL) NovaAuthConfig.Backend.USB_CH341
            else NovaAuthConfig.Backend.LOCAL
            NovaAuthConfig.setBackend(this, next)
            (authRow.getChildAt(authRow.childCount - 1) as TextView).text = label(next)
        }, NovaUi.buttonParams(this))
        content.addView(auth, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        val update = NovaUi.section(this, "Software-Update")
        updateStatus = NovaUi.text(this, "Neue Versionen kommen online. Jede Datei wird vor der Installation geprüft.", 17f, NovaUi.INK)
        update.addView(updateStatus)
        updateButton = NovaUi.button(this, "Nach Updates suchen", filled = true, iconRes = R.drawable.ic_download) { onUpdateClicked() }
        update.addView(updateButton, NovaUi.buttonParams(this))
        content.addView(update, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        val settings = NovaSettings(this)
        val prefs = NovaUi.section(this, "Einstellungen")
        prefs.addView(NovaForms.switchRow(this, R.drawable.ic_sparkle, "Intro beim Start", settings.introEnabled) { settings.introEnabled = it })
        prefs.addView(NovaUi.hairline(this))
        prefs.addView(NovaForms.switchRow(this, R.drawable.ic_download, "Automatisch nach Updates suchen", settings.autoUpdateCheck) { settings.autoUpdateCheck = it })
        content.addView(prefs, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        val data = NovaUi.section(this, "Daten")
        data.addView(NovaUi.text(this, "Verlauf und Energieaufzeichnung liegen in Android/data/$packageName/files. Eigene Automationen, Profile und Funktionsprüfungen bleiben beim Löschen erhalten.", 16f, NovaUi.GRAPHITE))
        val clearMessage = NovaUi.text(this, "", 16f, NovaUi.GRAPHITE).apply { visibility = android.view.View.GONE }
        data.addView(NovaUi.button(this, "Verlauf und Energiedaten löschen", iconRes = R.drawable.ic_trash) {
            NovaForms.confirm(this, "Daten löschen?", "Verlauf der Automationen und Energieaufzeichnung werden gelöscht. Das lässt sich nicht rückgängig machen.", "Löschen") {
                runtime.clearRecordedData()
                clearMessage.text = "Gelöscht."
                NovaList.reveal(clearMessage)
            }
        }, NovaUi.buttonParams(this))
        data.addView(clearMessage.apply { setPadding(0, NovaUi.dp(context, 10), 0, 0) })
        data.addView(android.view.View(this), android.widget.LinearLayout.LayoutParams(0, NovaUi.dp(this, 16)))
        content.addView(data, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        val about = NovaUi.section(this)
        about.addView(NovaForms.choiceRow(this, R.drawable.ic_key, "Lizenzen und Marken", "GPL 3.0") {
            startActivity(android.content.Intent(this, LicensesActivity::class.java))
        })
        content.addView(about, NovaUi.block(this, NovaUi.SECTION_GAP_DP))
    }

    private fun label(backend: NovaAuthConfig.Backend) = when (backend) {
        NovaAuthConfig.Backend.LOCAL -> "Firmware"
        NovaAuthConfig.Backend.USB_CH341 -> "MFi-Chip (USB)"
    }

    private fun onUpdateClicked() {
        if (busy) return
        busy = true
        val release = pending
        val manager = UpdateManager(this)
        Thread {
            try {
                if (release == null) {
                    show("Suche …")
                    val found = manager.findNewer(BuildInfo.versionName(this))
                    pending = found
                    if (found == null) show("NØVA ist aktuell.")
                    else show("Version ${found.tagName} ist verfügbar.", "Laden und installieren")
                } else {
                    val apk = manager.downloadVerified(release) { done, total ->
                        val percent = total?.let { " ${done * 100 / it} %" } ?: ""
                        show("Lade ${release.tagName}$percent …")
                    }
                    show("Geprüft. Android fragt jetzt nach der Bestätigung.")
                    UpdateInstaller.install(this, apk)
                }
            } catch (failure: Exception) {
                show("Update nicht möglich: ${failure.message ?: failure.javaClass.simpleName}")
            } finally {
                busy = false
            }
        }.start()
    }

    private fun show(status: String, button: String? = null) = runOnUiThread {
        updateStatus.text = status
        if (button != null) (updateButton.getChildAt(updateButton.childCount - 1) as TextView).text = button
    }
}
