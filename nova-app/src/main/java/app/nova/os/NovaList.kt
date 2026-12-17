package app.nova.os

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Listeneintrag mit Ring-Symbol, Titel, Beschreibung, Status und einer Aktion rechts.
 * Das Ergebnis der Aktion erscheint unter dem Text und blendet kurz ein.
 */
object NovaList {

    fun item(
        context: Context,
        iconRes: Int,
        title: String,
        subtitle: String?,
        status: Pair<String, Int>?,
        actionLabel: String,
        actionIcon: Int,
        onAction: () -> String,
    ): View {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, NovaUi.dp(context, 20), 0, NovaUi.dp(context, 20))
        }
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        line.addView(NovaUi.ringIcon(context, iconRes, 56))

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
            setPadding(NovaUi.dp(context, 76), NovaUi.dp(context, 14), 0, 0)
        }
        line.addView(NovaUi.button(context, actionLabel, iconRes = actionIcon) {
            result.text = onAction()
            reveal(result)
        })
        outer.addView(line)
        outer.addView(result)
        return outer
    }

    /** Fügt Einträge mit Haarlinien dazwischen in [container] ein. */
    fun fill(container: LinearLayout, items: List<View>) {
        items.forEachIndexed { index, view ->
            if (index > 0) container.addView(NovaUi.hairline(container.context))
            container.addView(view)
        }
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
