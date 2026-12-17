package app.nova.os

import android.app.Activity
import android.os.Bundle

/**
 * Lizenzen und Marken. NØVA OS wird als APK weitergegeben und steht unter der GPL-3.0; der
 * Quelltext liegt öffentlich auf GitHub, der Lizenztext ist in der App enthalten.
 */
class LicensesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Lizenzen")

        val nova = NovaUi.section(this, "NØVA OS")
        nova.addView(NovaUi.row(this, R.drawable.ic_chip, "Lizenz", "GNU GPL 3.0"))
        nova.addView(NovaUi.hairline(this))
        nova.addView(NovaUi.row(this, R.drawable.ic_download, "Quelltext", "github.com/zdxn537/nova-os"))
        nova.addView(NovaUi.text(this, "Basiert auf DiPlay (shihabal3amri) und xcertplay (shilapi), beide GPL 3.0. Wer NØVA weitergibt, muss den Quelltext mitgeben und diese Hinweise erhalten.", 16f, NovaUi.GRAPHITE)
            .apply { setPadding(0, 0, 0, NovaUi.dp(context, 16)) })
        content.addView(nova)

        val libs = NovaUi.section(this, "Verwendete Bibliotheken")
        libs.addView(NovaUi.row(this, null, "Kotlin Standardbibliothek (JetBrains)", "Apache 2.0"))
        libs.addView(NovaUi.hairline(this))
        libs.addView(NovaUi.row(this, null, "kotlinx.serialization (JetBrains)", "Apache 2.0"))
        libs.addView(NovaUi.hairline(this))
        libs.addView(NovaUi.row(this, null, "Schrift Roboto (vom System)", "Apache 2.0"))
        content.addView(libs, NovaUi.block(this, NovaUi.GAP_DP))

        val marks = NovaUi.section(this, "Marken")
        marks.addView(NovaUi.text(this, "CarPlay ist eine Marke von Apple Inc. BYD und SEAL U sind Marken der BYD Company Ltd. NØVA OS ist ein privates Projekt ohne Verbindung zu Apple oder BYD und wird von beiden weder unterstützt noch geprüft.", 16f, NovaUi.GRAPHITE)
            .apply { setPadding(0, NovaUi.dp(context, 4), 0, NovaUi.dp(context, 16)) })
        content.addView(marks, NovaUi.block(this, NovaUi.GAP_DP))

        val text = NovaUi.section(this, "Lizenztext GNU GPL 3.0")
        val gpl = assets.open("licenses/GPL-3.0.txt").bufferedReader().use { it.readText() }
        text.addView(NovaUi.text(this, gpl, 13f, NovaUi.GRAPHITE, face = android.graphics.Typeface.MONOSPACE)
            .apply { setPadding(0, NovaUi.dp(context, 4), 0, NovaUi.dp(context, 16)); setLineSpacing(0f, 1.1f) })
        content.addView(text, NovaUi.block(this, NovaUi.GAP_DP))
    }
}
