package app.nova.os

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.nova.automation.ActionStep

/**
 * Schrittliste für Automationen und Komfortprofile: Funktionen mit Wert aus dem
 * Fahrzeugprofil, eingebettete Komfortprofile und Wartezeiten. Hinzufügen, ändern, entfernen.
 * [view] enthält Liste und Knöpfe; [steps] ist der aktuelle Stand.
 */
class StepsEditor(
    private val context: Context,
    private val runtime: NovaRuntime,
    initial: List<ActionStep>,
    /** Dieses Profil nicht zur Auswahl anbieten (ein Profil bettet sich nicht selbst ein). */
    private val excludeProfileId: String? = null,
    allowWait: Boolean = true,
) {
    var steps: List<ActionStep> = initial
        private set

    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(list)
        val add = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, NovaUi.dp(context, 12), 0, NovaUi.dp(context, 16))
        }
        add.addView(NovaUi.button(context, "Funktion", iconRes = R.drawable.ic_plus) { addVehicleStep() })
        add.addView(NovaUi.button(context, "Komfortprofil", iconRes = R.drawable.ic_person) { pickProfile { setStep(null, ActionStep.ActivateProfile(it)) } }, spaced())
        if (allowWait) {
            add.addView(NovaUi.button(context, "Warten", iconRes = R.drawable.ic_timer) { pickWait { setStep(null, ActionStep.Wait(it)) } }, spaced())
        }
        addView(add)
    }

    init {
        render()
    }

    private fun render() {
        list.removeAllViews()
        if (steps.isEmpty()) {
            list.addView(NovaUi.text(context, "Noch kein Schritt. Füge eine Funktion oder ein Komfortprofil hinzu.", 16f, NovaUi.GRAPHITE)
                .apply { setPadding(0, NovaUi.dp(context, 8), 0, NovaUi.dp(context, 4)) })
            return
        }
        steps.forEachIndexed { index, step ->
            if (index > 0) list.addView(NovaUi.hairline(context))
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val row = when (step) {
                is ActionStep.Vehicle -> NovaForms.choiceRow(context, NovaLabels.actuatorIcon(step.actuator), NovaLabels.actuator(step.actuator),
                    NovaForms.valueLabel(step.value, step.actuator)) { changeValue(index, step) }
                is ActionStep.ActivateProfile -> NovaForms.choiceRow(context, R.drawable.ic_person, "Komfortprofil",
                    runtime.profiles.get(step.profileId)?.name ?: step.profileId) { pickProfile { setStep(index, ActionStep.ActivateProfile(it)) } }
                is ActionStep.Wait -> NovaForms.choiceRow(context, R.drawable.ic_timer, "Warten",
                    NovaLabels.duration(step.millis)) { pickWait { setStep(index, ActionStep.Wait(it)) } }
            }
            line.addView(row, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            line.addView(removeButton(index), LinearLayout.LayoutParams(NovaUi.dp(context, 52), NovaUi.dp(context, 52))
                .apply { marginStart = NovaUi.dp(context, 12) })
            list.addView(line)
        }
    }

    private fun removeButton(index: Int): View = FrameLayout(context).apply {
        background = NovaUi.circle(NovaUi.SURFACE_2)
        addView(NovaUi.icon(context, R.drawable.ic_trash, 22, NovaUi.GRAPHITE),
            FrameLayout.LayoutParams(NovaUi.dp(context, 22), NovaUi.dp(context, 22), Gravity.CENTER))
        contentDescription = "Schritt entfernen"
        NovaUi.pressable(this) {
            steps = steps.filterIndexed { i, _ -> i != index }
            render()
        }
    }

    private fun setStep(index: Int?, step: ActionStep) {
        val next = steps.toMutableList()
        if (index == null) next += step else next[index] = step
        steps = next
        render()
    }

    /** Funktionen, die das Fahrzeugprofil kennt und für die es Werte gibt, nach Namen sortiert. */
    private fun actuators() = runtime.vehicleProfile.writes.values
        .filter { it.available && NovaForms.valueOptions(it).isNotEmpty() }
        .sortedBy { NovaLabels.actuator(it.actuator) }

    private fun addVehicleStep() {
        val specs = actuators()
        NovaForms.choose(context, "Funktion", specs.map { NovaLabels.actuator(it.actuator) }) { i ->
            val spec = specs[i]
            val options = NovaForms.valueOptions(spec)
            NovaForms.choose(context, NovaLabels.actuator(spec.actuator), options.map { NovaForms.valueLabel(it, spec.actuator) }) { j ->
                setStep(null, ActionStep.Vehicle(spec.actuator, options[j]))
            }
        }
    }

    private fun changeValue(index: Int, step: ActionStep.Vehicle) {
        val spec = runtime.vehicleProfile.write(step.actuator) ?: return
        val options = NovaForms.valueOptions(spec)
        NovaForms.choose(context, NovaLabels.actuator(step.actuator), options.map { NovaForms.valueLabel(it, step.actuator) }) { j ->
            setStep(index, step.copy(value = options[j]))
        }
    }

    private fun pickProfile(onPick: (String) -> Unit) {
        val all = runtime.profiles.all.filter { it.id != excludeProfileId }
        NovaForms.choose(context, "Komfortprofil", all.map { it.name }) { onPick(all[it].id) }
    }

    private fun pickWait(onPick: (Long) -> Unit) {
        NovaForms.choose(context, "Warten", WAIT_MINUTES.map { "$it min" }) { onPick(WAIT_MINUTES[it] * 60_000L) }
    }

    private fun spaced() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { marginStart = NovaUi.dp(context, 12) }

    private companion object {
        val WAIT_MINUTES = listOf(1L, 2L, 5L, 10L, 15L, 20L, 30L)
    }
}
