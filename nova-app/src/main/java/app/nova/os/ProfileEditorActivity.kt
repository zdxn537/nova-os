package app.nova.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.nova.automation.Profile
import app.nova.automation.UserProfiles

/**
 * Eigenes Komfortprofil anlegen oder ändern: Name, kurze Beschreibung, Einstellungen.
 * Ein Profil darf auf anderen aufbauen (z. B. Komfort-Basis plus Sitzheizung). Vor dem
 * Sichern prüft die Engine Werte, unbekannte Teile und gegenseitige Einbettung.
 */
class ProfileEditorActivity : Activity() {

    private lateinit var runtime: NovaRuntime
    private var existing: Profile? = null
    private lateinit var nameInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var steps: StepsEditor
    private lateinit var message: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtime = NovaRuntime.get(this)
        existing = intent.getStringExtra(EXTRA_ID)?.let { id -> runtime.userProfiles.firstOrNull { it.id == id } }
        val content = NovaUi.screen(this, if (existing == null) "Neues Komfortprofil" else "Profil bearbeiten")

        val name = NovaUi.section(this, "Name und Beschreibung")
        nameInput = NovaForms.input(this, existing?.name.orEmpty(), "z. B. Langstrecke")
        name.addView(nameInput, fieldParams(10))
        descriptionInput = NovaForms.input(this, existing?.description.orEmpty(), "Wofür ist das Profil? (optional)")
        name.addView(descriptionInput, fieldParams(14))
        content.addView(name)

        val settings = NovaUi.section(this, "Einstellungen")
        steps = StepsEditor(this, runtime, existing?.settings.orEmpty(), excludeProfileId = existing?.id)
        settings.addView(steps.view)
        content.addView(settings, NovaUi.block(this, NovaUi.GAP_DP))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(NovaUi.button(this, "Sichern", filled = true, iconRes = R.drawable.ic_check) { save() })
        existing?.let { saved ->
            actions.addView(NovaUi.button(this, "Anwenden", iconRes = R.drawable.ic_play) {
                show(runtime.activate(saved).joinToString("\n") { NovaLabels.outcome(it) }.ifEmpty { "Keine Fahrzeugschritte." }, NovaUi.GRAPHITE)
            }, spaced())
            actions.addView(NovaUi.button(this, "Löschen", iconRes = R.drawable.ic_trash) { delete() }, spaced())
        }
        content.addView(actions, NovaUi.block(this, NovaUi.SECTION_GAP_DP))
        message = NovaForms.problemText(this)
        content.addView(message)
    }

    private fun draft(): Profile {
        val name = nameInput.text.toString().trim()
        return Profile(
            id = existing?.id ?: runtime.newProfileId(name),
            name = name,
            description = descriptionInput.text.toString().trim().ifEmpty { null },
            settings = steps.steps,
        )
    }

    private fun save() {
        val problems = runtime.saveProfile(draft())
        if (problems.isEmpty()) {
            setResult(RESULT_OK)
            finish()
        } else {
            show(problems.joinToString("\n") { problemText(it) })
        }
    }

    private fun delete() {
        val profile = existing ?: return
        val users = runtime.profileUsedBy(profile.id)
        if (users.isNotEmpty()) {
            show("Wird noch verwendet von: ${users.joinToString()}. Erst dort entfernen.")
            return
        }
        NovaForms.confirm(this, "Profil löschen?", "„${profile.name}“ wird entfernt. Das lässt sich nicht rückgängig machen.", "Löschen") {
            runtime.deleteProfile(profile.id)
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun show(text: String, color: Int = NovaUi.CORAL) {
        message.setTextColor(color)
        message.text = text
        NovaList.reveal(message)
    }

    private fun fieldParams(bottomDp: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = NovaUi.dp(this@ProfileEditorActivity, bottomDp) }

    private fun spaced() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginStart = NovaUi.dp(this@ProfileEditorActivity, 12) }

    companion object {
        const val EXTRA_ID = "profile_id"

        fun open(context: Context, id: String? = null) {
            context.startActivity(Intent(context, ProfileEditorActivity::class.java).apply {
                if (id != null) putExtra(EXTRA_ID, id)
            })
        }

        fun problemText(problem: UserProfiles.Problem): String = when (problem) {
            UserProfiles.Problem.NAME_MISSING -> "Gib dem Profil einen Namen."
            UserProfiles.Problem.NO_SETTING -> "Füge mindestens eine Einstellung hinzu."
            UserProfiles.Problem.INVALID_VALUE -> "Ein Wert liegt außerhalb des erlaubten Bereichs."
            UserProfiles.Problem.UNKNOWN_ACTUATOR -> "Eine Funktion gibt es in diesem Fahrzeug nicht."
            UserProfiles.Problem.UNKNOWN_PROFILE -> "Ein eingebettetes Profil gibt es nicht mehr."
            UserProfiles.Problem.CYCLE -> "Die Profile würden sich gegenseitig endlos einbetten."
        }
    }
}
