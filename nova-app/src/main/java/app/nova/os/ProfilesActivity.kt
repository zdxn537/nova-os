package app.nova.os

import android.app.Activity
import android.os.Bundle

/** NØVA Komfort: Komfortprofile ansehen und im Simulator anwenden. */
class ProfilesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Komfort")
        val runtime = NovaRuntime.get(this)

        val items = runtime.profiles.all.map { profile ->
            val report = runtime.report(profile)
            val subtitle = buildString {
                append(profile.description ?: NovaLabels.actuatorCount(report.actuators))
                if (profile.experimental) append(" Experimentell.")
                if (report.invalidValues.isNotEmpty()) append(" Ungültig: ").append(report.invalidValues.joinToString())
            }
            NovaList.item(
                context = this,
                iconRes = NovaLabels.profileIcon(profile.id),
                title = profile.name,
                subtitle = subtitle,
                status = NovaLabels.readiness(report.readyToEnable, report.runnableAfterUnlock),
                actionLabel = "Anwenden",
                actionIcon = R.drawable.ic_check,
            ) {
                runtime.activate(profile).joinToString("\n") { NovaLabels.outcome(it) }.ifEmpty { "Keine Fahrzeugschritte." }
            }
        }
        NovaList.fill(content, items)
    }
}
