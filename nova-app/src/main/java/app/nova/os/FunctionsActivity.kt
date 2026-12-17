package app.nova.os

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.LinearLayout
import app.nova.automation.CapabilityConfirmations.Verdict

/**
 * Freischaltassistent: jede Fahrzeugfunktion einmal im Stand prüfen. NØVA setzt einen gut
 * sichtbaren Wert, der Fahrer sagt, ob das Fahrzeug reagiert hat, danach stellt NØVA den
 * alten Wert wieder her. Bestätigte Funktionen dürfen Automationen nutzen; gescheiterte
 * schaltet NØVA ab.
 */
class FunctionsActivity : Activity() {

    private lateinit var content: LinearLayout
    private lateinit var runtime: NovaRuntime

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = NovaUi.screen(this, "Fahrzeugfunktionen")
        runtime = NovaRuntime.get(this)
        render()
    }

    private fun render() {
        content.removeAllViews()
        val confirmed = runtime.verdicts.count { it.value == Verdict.CONFIRMED }
        val total = runtime.baseProfile.writes.values.count { it.available }
        val intro = NovaUi.section(this)
        intro.addView(NovaUi.row(this, R.drawable.ic_check, "Bestätigt", "$confirmed von $total", if (confirmed == total) NovaUi.LEAF else NovaUi.INK))
        intro.addView(NovaUi.text(this, "Prüfe jede Funktion einmal im Stand. NØVA setzt einen Wert, du sagst, ob das Fahrzeug reagiert hat, danach wird zurückgestellt. Erst bestätigte Funktionen dürfen Automationen im Fahrzeug nutzen.", 16f, NovaUi.GRAPHITE)
            .apply { setPadding(0, 0, 0, NovaUi.dp(context, 16)) })
        content.addView(intro)
        content.addView(android.view.View(this), NovaUi.block(this, NovaUi.GAP_DP).apply { height = 0 })

        val specs = runtime.baseProfile.writes.values.sortedBy { NovaLabels.actuator(it.actuator) }
        val items = specs.map { spec ->
            val verdict = runtime.verdicts[spec.actuator]
            val status = when {
                !spec.available -> "Im Fahrzeugprofil nicht verfügbar" to NovaUi.GRAPHITE
                verdict == Verdict.CONFIRMED -> "Bestätigt" to NovaUi.LEAF
                verdict == Verdict.FAILED -> "Funktioniert nicht, abgeschaltet" to NovaUi.CORAL
                else -> "Ungeprüft" to NovaUi.AMBER
            }
            val subtitle = buildString {
                append(if (spec.guard == "stationary") "Nur in P und im Stand." else "Jederzeit prüfbar.")
                if (spec.experimental) append(" Experimentell, firmwareabhängig.")
            }
            NovaList.item(
                context = this,
                iconRes = NovaLabels.actuatorIcon(spec.actuator),
                title = NovaLabels.actuator(spec.actuator),
                subtitle = subtitle,
                status = status,
                actionLabel = if (verdict == null) "Prüfen" else "Neu prüfen",
                actionIcon = R.drawable.ic_play,
            ) { check(spec.actuator) }
        }
        NovaList.fill(content, items)
    }

    /** Ablauf einer Prüfung; das Ergebnis erscheint unter der Zeile. */
    private fun check(actuator: String): String {
        val name = NovaLabels.actuator(actuator)
        if (!runtime.mayTest(actuator)) return "Jetzt nicht: Fahrzeug in P stellen und anhalten."
        val result = runtime.testFunction(actuator) ?: return "Für diese Funktion gibt es keinen Prüfwert."
        val (before, outcome) = result
        val sent = NovaForms.valueLabel(outcome.value, actuator)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Hat das Fahrzeug reagiert?")
            .setMessage("NØVA hat $name auf „$sent“ gestellt (${NovaLabels.result(outcome.result)}). Danach wird der alte Wert wiederhergestellt.")
            .setPositiveButton("Ja") { _, _ -> finish(actuator, before, Verdict.CONFIRMED) }
            .setNegativeButton("Nein") { _, _ -> finish(actuator, before, Verdict.FAILED) }
            .setNeutralButton("Weiß nicht") { _, _ -> finish(actuator, before, null) }
            .setCancelable(false)
            .show()
        return "$name auf „$sent“ gestellt."
    }

    private fun finish(actuator: String, before: app.nova.automation.SignalValue?, verdict: Verdict?) {
        runtime.restoreFunction(actuator, before)
        runtime.setVerdict(actuator, verdict)
        render()
    }
}
