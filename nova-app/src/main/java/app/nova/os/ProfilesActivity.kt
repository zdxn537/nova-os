package app.nova.os

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout

/** NØVA Komfort: Komfortprofile ansehen, anwenden, eigene anlegen und bearbeiten. */
class ProfilesActivity : Activity() {

    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = NovaUi.screen(this, "Komfort")
    }

    /** Bei jeder Rückkehr neu aufbauen: der Editor kann Profile angelegt oder gelöscht haben. */
    override fun onResume() {
        super.onResume()
        content.removeAllViews()
        render()
    }

    private fun render() {
        val runtime = NovaRuntime.get(this)
        content.addView(NovaUi.button(this, "Neues Komfortprofil", filled = true, iconRes = R.drawable.ic_plus) {
            ProfileEditorActivity.open(this)
        }, NovaUi.buttonParams(this).apply { topMargin = 0; bottomMargin = NovaUi.dp(this@ProfilesActivity, 20) })

        val items = runtime.profiles.all.map { profile ->
            val report = runtime.report(profile)
            val own = runtime.isUserProfile(profile)
            val subtitle = buildString {
                if (own) append("Eigenes. ")
                append(profile.description ?: NovaLabels.actuatorCount(report.actuators))
                if (profile.experimental) append(" Experimentell.")
                if (report.invalidValues.isNotEmpty()) append(" Ungültig: ").append(report.invalidValues.joinToString())
            }
            NovaList.item(
                context = this,
                iconRes = if (own) R.drawable.ic_person else NovaLabels.profileIcon(profile.id),
                title = profile.name,
                subtitle = subtitle,
                status = NovaLabels.readiness(report.readyToEnable, report.runnableAfterUnlock),
                actionLabel = if (own) "Bearbeiten" else "Anwenden",
                actionIcon = if (own) R.drawable.ic_edit else R.drawable.ic_check,
            ) {
                if (own) {
                    ProfileEditorActivity.open(this, profile.id)
                    ""
                } else {
                    runtime.activate(profile).joinToString("\n") { NovaLabels.outcome(it) }.ifEmpty { "Keine Fahrzeugschritte." }
                }
            }
        }
        NovaList.fill(content, items)
    }
}
