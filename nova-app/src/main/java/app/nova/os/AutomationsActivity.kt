package app.nova.os

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** NØVA Automationen: Abläufe ein- und ausschalten, im Simulator testen, Verlauf ansehen. */
class AutomationsActivity : Activity() {

    private lateinit var runtime: NovaRuntime
    private lateinit var history: LinearLayout
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = NovaUi.screen(this, "Automationen")
        runtime = NovaRuntime.get(this)
    }

    /** Bei jeder Rückkehr neu aufbauen: der Editor kann Automationen angelegt oder gelöscht haben. */
    override fun onResume() {
        super.onResume()
        content.removeAllViews()
        render()
    }

    private fun render() {
        content.addView(NovaUi.button(this, "Neue Automation", filled = true, iconRes = R.drawable.ic_plus) {
            AutomationEditorActivity.open(this)
        }, NovaUi.buttonParams(this).apply { topMargin = 0; bottomMargin = NovaUi.dp(this@AutomationsActivity, 20) })

        val drive = NovaList.item(
            context = this,
            iconRes = R.drawable.ic_power,
            title = "Fahrt simulieren",
            subtitle = "Zündung an. Es laufen nur eingeschaltete Automationen, mit allen Regeln.",
            status = null,
            actionLabel = "Zündung an",
            actionIcon = R.drawable.ic_power,
        ) {
            val names = runtime.simulatePowerOn().mapNotNull { id -> runtime.automations.firstOrNull { it.id == id }?.name }
            showHistory()
            if (names.isEmpty()) "Keine Automation ist gelaufen." else "Gelaufen: " + names.joinToString(", ")
        }

        val items = listOf(drive) + runtime.automations.map { automation ->
            val report = runtime.report(automation)
            val subtitle = buildString {
                append(NovaLabels.trigger(automation.triggers.firstOrNull()))
                append(", ").append(NovaLabels.actuatorCount(report.actuators))
                if (report.missingSignals.isNotEmpty()) append(". Signal fehlt: ").append(report.missingSignals.joinToString())
                if (report.unknownProfiles.isNotEmpty()) append(". Profil fehlt: ").append(report.unknownProfiles.joinToString())
                if (report.invalidValues.isNotEmpty()) append(". Ungültig: ").append(report.invalidValues.joinToString())
            }
            val toggle = NovaList.Toggle(
                checked = runtime.isEnabled(automation),
                enabled = runtime.canEnable(automation) || runtime.isEnabled(automation),
                description = "${automation.name} einschalten",
                deniedText = "Erst einschaltbar, wenn das Fahrzeug jede Funktion bestätigt hat.",
            ) { on -> runtime.setEnabled(automation, on) }
            if (runtime.isUserAutomation(automation)) {
                return@map NovaList.item(
                    context = this,
                    iconRes = R.drawable.ic_sparkle,
                    title = automation.name,
                    subtitle = "Eigene, $subtitle",
                    status = NovaLabels.readiness(report.readyToEnable, report.runnableAfterUnlock),
                    actionLabel = "Bearbeiten",
                    actionIcon = R.drawable.ic_edit,
                    toggle = toggle,
                ) {
                    AutomationEditorActivity.open(this, automation.id)
                    ""
                }
            }
            NovaList.item(
                context = this,
                iconRes = NovaLabels.automationIcon(automation.id),
                title = automation.name,
                subtitle = subtitle,
                status = NovaLabels.readiness(report.readyToEnable, report.runnableAfterUnlock),
                actionLabel = "Testen",
                actionIcon = R.drawable.ic_play,
                toggle = toggle,
            ) {
                when (val outcome = runtime.test(automation)) {
                    is NovaRuntime.TestOutcome.Ran ->
                        outcome.steps.joinToString("\n") { NovaLabels.outcome(it) }.ifEmpty { "Gelaufen, ohne Fahrzeugschritte." }
                    is NovaRuntime.TestOutcome.Skipped -> "Nicht gelaufen: ${NovaLabels.skip(outcome.reason)}"
                    NovaRuntime.TestOutcome.NoTrigger -> "Kein Auslöser festgelegt."
                }
            }
        }
        NovaList.fill(content, items)

        history = NovaUi.section(this, "Verlauf")
        content.addView(history, NovaUi.block(this, NovaUi.SECTION_GAP_DP))
        showHistory()
    }

    /** Verlauf neu aufbauen: jede Ausführung mit Uhrzeit, Ergebnis und Farbe. */
    private fun showHistory() {
        while (history.childCount > 1) history.removeViewAt(1)
        val entries = runtime.executions.entries.take(HISTORY_ROWS)
        if (entries.isEmpty()) {
            history.addView(NovaUi.text(this, "Noch nichts gelaufen. Schalte eine Automation ein und simuliere eine Fahrt.", 16f, NovaUi.GRAPHITE)
                .apply { setPadding(0, NovaUi.dp(context, 12), 0, 0) })
            return
        }
        val time = SimpleDateFormat("EE HH:mm", Locale.GERMANY)
        entries.forEachIndexed { i, entry ->
            if (i > 0) history.addView(NovaUi.hairline(this))
            val name = runtime.automations.firstOrNull { it.id == entry.automationId }?.name ?: entry.automationId
            val (text, color) = NovaLabels.execution(entry.outcome)
            val row = NovaUi.row(this, NovaLabels.automationIcon(entry.automationId), name, text, color)
            row.addView(NovaUi.text(this, time.format(Date(entry.atMs)), 16f, NovaUi.GRAPHITE).apply {
                fontFeatureSettings = "tnum"
                gravity = Gravity.END
                minWidth = NovaUi.dp(context, 132)
            })
            history.addView(row)
        }
        history.addView(NovaUi.button(this, "Verlauf leeren") {
            runtime.clearHistory()
            showHistory()
        }, NovaUi.buttonParams(this))
    }

    private companion object {
        const val HISTORY_ROWS = 12
    }
}
