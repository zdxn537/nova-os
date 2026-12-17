package app.nova.os

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/**
 * Listeneintrag mit Ring-Symbol, Titel, Beschreibung, Status und einer Aktion rechts.
 * Das Ergebnis der Aktion erscheint unter dem Text und blendet kurz ein.
 */
object NovaList {

    /**
     * Schalter rechts neben der Aktion. [onChange] liefert false, wenn der neue Zustand nicht
     * erlaubt ist; der Schalter springt dann zurück und [deniedText] erscheint darunter.
     */
    class Toggle(
        val checked: Boolean,
        val enabled: Boolean,
        val description: String,
        val deniedText: String,
        val onChange: (Boolean) -> Boolean,
    )

    fun item(
        context: Context,
        iconRes: Int,
        title: String,
        subtitle: String?,
        status: Pair<String, Int>?,
        actionLabel: String,
        actionIcon: Int,
        toggle: Toggle? = null,
        onAction: () -> String,
    ): View {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, NovaUi.dp(context, 18), 0, NovaUi.dp(context, 18))
        }
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        line.addView(NovaUi.tileColor(iconRes)?.let { NovaUi.tile(context, iconRes, 52, it) } ?: NovaUi.ringIcon(context, iconRes, 52))

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(NovaUi.dp(context, 20), 0, NovaUi.dp(context, 20), 0)
            addView(NovaUi.text(context, title, 21f, NovaUi.INK))
            if (!subtitle.isNullOrBlank()) {
                addView(NovaUi.text(context, subtitle, 16f, NovaUi.GRAPHITE).apply { setPadding(0, NovaUi.dp(context, 4), 0, 0) })
            }
            if (status != null) {
                addView(NovaUi.status(context, status.first, status.second).apply { setPadding(0, NovaUi.dp(context, 8), 0, 0) })
            }
        }
        line.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val result = NovaUi.text(context, "", 16f, NovaUi.GRAPHITE).apply {
            visibility = View.GONE
            setPadding(NovaUi.dp(context, 72), NovaUi.dp(context, 14), 0, 0)
        }
        line.addView(NovaUi.button(context, actionLabel, iconRes = actionIcon) {
            val text = onAction()
            if (text.isNotEmpty()) {
                result.text = text
                reveal(result)
            }
        })
        if (toggle != null) {
            line.addView(switch(context, toggle, result), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = NovaUi.dp(context, 24) })
        }
        outer.addView(line)
        outer.addView(result)
        return outer
    }

    /** Schalter wie in iOS: an = Grün, aus = Grau, Knopf weiß. Groß genug für den Finger im Auto. */
    private fun switch(context: Context, toggle: Toggle, result: TextView): Switch = Switch(context).apply {
        isChecked = toggle.checked
        isEnabled = toggle.enabled
        contentDescription = toggle.description
        minimumHeight = NovaUi.dp(context, NovaUi.BUTTON_HEIGHT_DP)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        trackTintList = ColorStateList(states, intArrayOf(NovaUi.LEAF, NovaUi.SMOKE))
        alpha = if (toggle.enabled) 1f else 0.35f
        setOnCheckedChangeListener(listener(toggle, result))
    }

    /** Lehnt [Toggle.onChange] ab, springt der Schalter ohne erneuten Aufruf zurück. */
    private fun listener(toggle: Toggle, result: TextView): CompoundButton.OnCheckedChangeListener =
        CompoundButton.OnCheckedChangeListener { button, checked ->
            if (!toggle.onChange(checked)) {
                button.setOnCheckedChangeListener(null)
                button.isChecked = !checked
                button.setOnCheckedChangeListener(listener(toggle, result))
                result.text = toggle.deniedText
                reveal(result)
            }
        }

    /** Legt die Einträge als Karte mit Haarlinien dazwischen in [container]. */
    fun fill(container: LinearLayout, items: List<View>) {
        val card = NovaUi.card(container.context)
        items.forEachIndexed { index, view ->
            if (index > 0) card.addView(NovaUi.hairline(container.context))
            card.addView(view)
        }
        container.addView(card)
    }

    /** Ergebnis einblenden: kurzes Alpha/Translation, Antwort auf die Aktion. */
    fun reveal(view: TextView) {
        view.visibility = View.VISIBLE
        if (!NovaMotion.enabled(view.context)) return
        view.alpha = 0f
        view.translationY = NovaUi.dp(view.context, 8).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(NovaMotion.EASE_OUT).start()
    }
}
