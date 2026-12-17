package app.nova.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.nova.automation.Automation
import app.nova.automation.Condition
import app.nova.automation.Op
import app.nova.automation.SignalKey
import app.nova.automation.SignalValue
import app.nova.automation.Trigger
import app.nova.automation.UserAutomations

/**
 * Eigene Automation anlegen oder ändern: Name, Auslöser (Wenn), Bedingung (Und nur wenn),
 * Schritte (Dann). Werte gibt es nur aus dem erlaubten Bereich des Fahrzeugprofils; vor dem
 * Sichern prüft die Engine alles, auch Endlosschleifen. Neue Automationen sind aus, bis der
 * Fahrer sie einschaltet.
 */
class AutomationEditorActivity : Activity() {

    private lateinit var runtime: NovaRuntime
    private lateinit var draft: Automation
    private var existingId: String? = null

    private lateinit var nameInput: EditText
    private lateinit var triggerRow: LinearLayout
    private lateinit var conditionRow: LinearLayout
    private lateinit var thresholdRow: LinearLayout
    private lateinit var steps: StepsEditor
    private lateinit var message: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtime = NovaRuntime.get(this)
        existingId = intent.getStringExtra(EXTRA_ID)
        draft = existingId?.let { id -> runtime.userAutomations.firstOrNull { it.id == id } }
            ?: Automation(id = "", name = "", triggers = listOf(TRIGGERS[0].second), actions = emptyList())
        val content = NovaUi.screen(this, if (existingId == null) "Neue Automation" else "Automation bearbeiten")

        val name = NovaUi.section(this, "Name")
        nameInput = NovaForms.input(this, draft.name, "z. B. Morgens warm")
        name.addView(nameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = NovaUi.dp(this@AutomationEditorActivity, 14) })
        content.addView(name)

        val whenCard = NovaUi.section(this, "Wenn")
        triggerRow = NovaForms.choiceRow(this, R.drawable.ic_power, "Auslöser", triggerLabel(draft.triggers.firstOrNull())) { pickTrigger() }
        whenCard.addView(triggerRow)
        content.addView(whenCard, NovaUi.block(this, NovaUi.GAP_DP))

        val ifCard = NovaUi.section(this, "Und nur wenn")
        conditionRow = NovaForms.choiceRow(this, R.drawable.ic_thermometer, "Bedingung", conditionLabel()) { pickCondition() }
        ifCard.addView(conditionRow)
        thresholdRow = NovaForms.choiceRow(this, null, "Grenze", thresholdLabel()) { pickThreshold() }
        ifCard.addView(NovaUi.hairline(this))
        ifCard.addView(thresholdRow)
        content.addView(ifCard, NovaUi.block(this, NovaUi.GAP_DP))
        updateThreshold()

        val thenCard = NovaUi.section(this, "Dann")
        steps = StepsEditor(this, runtime, draft.actions)
        thenCard.addView(steps.view)
        content.addView(thenCard, NovaUi.block(this, NovaUi.GAP_DP))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(NovaUi.button(this, "Sichern", filled = true, iconRes = R.drawable.ic_check) { save() })
        actions.addView(NovaUi.button(this, "Testen", iconRes = R.drawable.ic_play) { test() }, spaced())
        if (existingId != null) {
            actions.addView(NovaUi.button(this, "Löschen", iconRes = R.drawable.ic_trash) { delete() }, spaced())
        }
        content.addView(actions, NovaUi.block(this, NovaUi.SECTION_GAP_DP))
        message = NovaForms.problemText(this)
        content.addView(message)
    }

    // Auslöser

    private fun pickTrigger() = NovaForms.choose(this, "Auslöser", TRIGGERS.map { it.first }) { i ->
        draft = draft.copy(triggers = listOf(TRIGGERS[i].second))
        NovaForms.setChoice(triggerRow, TRIGGERS[i].first)
    }

    private fun triggerLabel(trigger: Trigger?): String =
        TRIGGERS.firstOrNull { (_, t) -> t == trigger || (t is Trigger.Manual && trigger is Trigger.Manual) }?.first
            ?: NovaLabels.trigger(trigger)

    // Bedingung

    private fun pickCondition() = NovaForms.choose(this, "Bedingung", CONDITIONS.map { it.label }) { i ->
        val kind = CONDITIONS[i]
        draft = draft.copy(conditions = kind.build(kind.default))
        NovaForms.setChoice(conditionRow, kind.label)
        updateThreshold()
    }

    private fun pickThreshold() {
        val kind = conditionKind() ?: return
        NovaForms.choose(this, kind.label, kind.values.map { kind.format(it) }) { i ->
            draft = draft.copy(conditions = kind.build(kind.values[i]))
            updateThreshold()
        }
    }

    private fun conditionKind(): ConditionKind? {
        val c = draft.conditions as? Condition.Compare ?: return null
        return CONDITIONS.firstOrNull { it.signal == c.signal.id && it.op == c.op }
    }

    private fun conditionLabel(): String = when {
        draft.conditions == Condition.Always -> CONDITIONS[0].label
        else -> conditionKind()?.label ?: "Eigene Bedingung (bleibt erhalten)"
    }

    private fun thresholdLabel(): String {
        val kind = conditionKind() ?: return "–"
        val v = ((draft.conditions as Condition.Compare).value as? SignalValue.Num)?.value ?: return "–"
        return kind.format(v)
    }

    private fun updateThreshold() {
        thresholdRow.visibility = if (conditionKind()?.values?.isNotEmpty() == true) View.VISIBLE else View.GONE
        NovaForms.setChoice(thresholdRow, thresholdLabel())
    }

    // Sichern, Testen, Löschen

    /** Entwurf mit Name und endgültiger ID; ein Schnellzugriff trägt die ID der Automation. */
    private fun finalDraft(): Automation {
        val name = nameInput.text.toString().trim()
        val id = existingId ?: runtime.newAutomationId(name)
        val triggers = draft.triggers.map { if (it is Trigger.Manual) Trigger.Manual(id) else it }
        return draft.copy(id = id, name = name, triggers = triggers, actions = steps.steps)
    }

    private fun save() {
        val automation = finalDraft()
        val problems = runtime.saveAutomation(automation)
        if (problems.isEmpty()) {
            setResult(RESULT_OK)
            finish()
        } else {
            showMessage(problems.joinToString("\n") { problemText(it) }, NovaUi.CORAL)
        }
    }

    private fun test() {
        val automation = finalDraft()
        val text = when (val outcome = runtime.test(automation)) {
            is NovaRuntime.TestOutcome.Ran ->
                outcome.steps.joinToString("\n") { NovaLabels.outcome(it) }.ifEmpty { "Gelaufen, ohne Fahrzeugschritte." }
            is NovaRuntime.TestOutcome.Skipped -> "Nicht gelaufen: ${NovaLabels.skip(outcome.reason)}"
            NovaRuntime.TestOutcome.NoTrigger -> "Kein Auslöser festgelegt."
        }
        showMessage("Test im Simulator:\n$text", NovaUi.GRAPHITE)
    }

    private fun delete() {
        val id = existingId ?: return
        NovaForms.confirm(this, "Automation löschen?", "„${draft.name}“ wird entfernt. Das lässt sich nicht rückgängig machen.", "Löschen") {
            runtime.deleteAutomation(id)
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun showMessage(text: String, color: Int) {
        message.setTextColor(color)
        message.text = text
        NovaList.reveal(message)
    }

    private fun spaced() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginStart = NovaUi.dp(this@AutomationEditorActivity, 12) }

    /** Eine einfache Bedingung: Signal, Vergleich, Grenzwerte zur Auswahl. */
    private class ConditionKind(
        val label: String,
        val signal: String?,
        val op: Op?,
        val values: List<Double>,
        val default: Double,
        val unit: String,
    ) {
        fun build(value: Double): Condition =
            if (signal == null || op == null) Condition.Always
            else Condition.Compare(SignalKey(signal), op, SignalValue.Num(value))

        fun format(value: Double) = NovaUi.format(value, unit)
    }

    companion object {
        const val EXTRA_ID = "automation_id"

        fun open(context: Context, id: String? = null) {
            context.startActivity(Intent(context, AutomationEditorActivity::class.java).apply {
                if (id != null) putExtra(EXTRA_ID, id)
            })
        }

        private val TRIGGERS: List<Pair<String, Trigger>> = listOf(
            "Zündung an" to Trigger.OnEvent("vehicle.power", "ON"),
            "Fahrzeug abgestellt" to Trigger.OnEvent("vehicle.power", "OFF"),
            "Sonnenuntergang" to Trigger.OnEvent("sun.sunset"),
            "Regen erkannt" to Trigger.OnEvent("rain.detected", "true"),
            "Schnellzugriff" to Trigger.Manual(""),
        )

        private val TEMPS = (-20..40).map { it.toDouble() }
        private val PERCENT = (1..9).map { it * 10.0 }
        private val CONDITIONS = listOf(
            ConditionKind("Immer", null, null, emptyList(), 0.0, ""),
            ConditionKind("Außentemperatur höchstens", "temp.outside", Op.LE, TEMPS, 5.0, "°C"),
            ConditionKind("Außentemperatur mindestens", "temp.outside", Op.GE, TEMPS, 25.0, "°C"),
            ConditionKind("Batterie höchstens", "battery.soc", Op.LE, PERCENT, 30.0, "%"),
        )

        fun problemText(problem: UserAutomations.Problem): String = when (problem) {
            UserAutomations.Problem.NAME_MISSING -> "Gib der Automation einen Namen."
            UserAutomations.Problem.NO_TRIGGER -> "Wähle einen Auslöser."
            UserAutomations.Problem.NO_ACTION -> "Füge mindestens eine Funktion oder ein Komfortprofil hinzu."
            UserAutomations.Problem.INVALID_VALUE -> "Ein Wert liegt außerhalb des erlaubten Bereichs."
            UserAutomations.Problem.UNKNOWN_ACTUATOR -> "Eine Funktion gibt es in diesem Fahrzeug nicht."
            UserAutomations.Problem.UNKNOWN_PROFILE -> "Ein Komfortprofil gibt es nicht mehr."
            UserAutomations.Problem.TRIGGER_CYCLE -> "Die Schritte würden die Automation endlos neu auslösen."
        }
    }
}
