package app.nova.os

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import app.nova.automation.SignalValue
import app.nova.automation.WriteSpec

/** Bausteine für Eingabeseiten: Textfeld, Auswahlzeile, Auswahlliste und erlaubte Werte. */
object NovaForms {

    /** Einzeiliges Textfeld auf erhöhter Fläche, groß genug für die Bedienung im Auto. */
    fun input(context: Context, value: String, hint: String): EditText = EditText(context).apply {
        setText(value)
        this.hint = hint
        textSize = 20f
        setTextColor(NovaUi.INK)
        setHintTextColor(NovaUi.GRAPHITE)
        typeface = NovaUi.REGULAR
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        background = NovaUi.rounded(NovaUi.SURFACE_2, NovaUi.dp(context, 14))
        setPadding(NovaUi.dp(context, 18), NovaUi.dp(context, 14), NovaUi.dp(context, 18), NovaUi.dp(context, 14))
        minimumHeight = NovaUi.dp(context, NovaUi.BUTTON_HEIGHT_DP)
    }

    /**
     * Zeile mit Beschriftung, aktuellem Wert und Pfeil; Tippen öffnet die Auswahl.
     * Liefert die Zeile; der Werttext ist ihr letztes Textfeld vor dem Pfeil.
     */
    fun choiceRow(context: Context, iconRes: Int?, label: String, value: String, onClick: () -> Unit): LinearLayout =
        NovaUi.row(context, iconRes, label, value).apply {
            addView(NovaUi.icon(context, R.drawable.ic_chevron_left, 20, NovaUi.GRAPHITE).apply {
                rotation = 180f
                (layoutParams as LinearLayout.LayoutParams).marginStart = NovaUi.dp(context, 10)
            })
            contentDescription = label
            NovaUi.pressable(this, onClick)
        }

    /** Zeile mit Schalter rechts, wie in den iOS-Einstellungen. */
    fun switchRow(context: Context, iconRes: Int?, label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout =
        NovaUi.row(context, iconRes, label, "").apply {
            removeViewAt(childCount - 1)
            addView(android.widget.Switch(context).apply {
                isChecked = checked
                contentDescription = label
                minimumHeight = NovaUi.dp(context, NovaUi.BUTTON_HEIGHT_DP)
                val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                thumbTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
                trackTintList = android.content.res.ColorStateList(states, intArrayOf(NovaUi.LEAF, NovaUi.SMOKE))
                setOnCheckedChangeListener { _, on -> onChange(on) }
            })
        }

    /** Ändert den Wert einer [choiceRow]. */
    fun setChoice(row: LinearLayout, value: String) {
        (row.getChildAt(row.childCount - 2) as TextView).text = value
    }

    /** Auswahlliste als dunkler Dialog. */
    fun choose(context: Context, title: String, options: List<String>, onPick: (Int) -> Unit) {
        AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setItems(options.toTypedArray()) { dialog, which ->
                dialog.dismiss()
                onPick(which)
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    /** Rückfrage vor einer Aktion, die sich nicht rückgängig machen lässt. */
    fun confirm(context: Context, title: String, message: String, action: String, onConfirm: () -> Unit) {
        AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(action) { _, _ -> onConfirm() }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    /** Hinweistext für Probleme beim Sichern, in Koralle. */
    fun problemText(context: Context): TextView = NovaUi.text(context, "", 16f, NovaUi.CORAL).apply {
        gravity = Gravity.START
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = NovaUi.dp(context, 12) }
    }

    /**
     * Erlaubte Werte eines Aktors laut Fahrzeugprofil: an/aus, die Werteliste oder der
     * Zahlenbereich in sinnvollen Schritten. Leer, wenn das Profil keine Werte kennt.
     */
    fun valueOptions(spec: WriteSpec): List<SignalValue> = when (spec.type) {
        "bool", null -> listOf(SignalValue.Bool(true), SignalValue.Bool(false))
        "enum" -> spec.enumValues.orEmpty().sorted().map { SignalValue.Enum(it) }
        "num" -> {
            val range = spec.range ?: 0.0..10.0
            val step = when {
                spec.actuator == "climate.target.driver" -> 0.5
                range.endInclusive - range.start > 30 -> 5.0
                else -> 1.0
            }
            generateSequence(range.start) { it + step }.takeWhile { it <= range.endInclusive + 1e-9 }
                .map { SignalValue.Num(it) }.toList()
        }
        else -> emptyList()
    }

    /** Lesbarer Wert, inklusive deutscher Namen für Werte aus dem Fahrzeugprofil. */
    fun valueLabel(value: SignalValue, actuator: String): String = when (value) {
        is SignalValue.Enum -> ENUM_LABELS[value.value] ?: value.value
        is SignalValue.Bool -> when (actuator) {
            "climate.recirc" -> if (value.value) "Umluft" else "Frischluft"
            else -> if (value.value) "an" else "aus"
        }
        else -> NovaLabels.value(value, actuator)
    }

    private val ENUM_LABELS = mapOf(
        "open" to "öffnen", "close" to "schließen", "tilt" to "ankippen", "stop" to "anhalten",
        "auto" to "automatisch", "manual" to "manuell",
        "face" to "Gesicht", "foot" to "Füße", "defrost" to "Scheibe",
    )
}
