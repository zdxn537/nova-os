package app.nova.os

import android.app.Activity
import android.os.Bundle

/** NØVA Automationen: Abläufe, Fahrzeugtauglichkeit und Test im Simulator. */
class AutomationsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Automationen")
        val runtime = NovaRuntime.get(this)

        val drive = NovaList.item(
            context = this,
            iconRes = R.drawable.ic_power,
            title = "Fahrt simulieren",
            subtitle = "Zündung an, mit allen Regeln: Bedingungen, Vorrang, Konflikte.",
            status = null,
            actionLabel = "Zündung an",
            actionIcon = R.drawable.ic_power,
        ) {
            val names = runtime.simulatePowerOn().mapNotNull { id -> runtime.automations.firstOrNull { it.id == id }?.name }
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
            NovaList.item(
                context = this,
                iconRes = NovaLabels.automationIcon(automation.id),
                title = automation.name,
                subtitle = subtitle,
                status = NovaLabels.readiness(report.readyToEnable, report.runnableAfterUnlock),
                actionLabel = "Testen",
                actionIcon = R.drawable.ic_play,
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
    }
}
