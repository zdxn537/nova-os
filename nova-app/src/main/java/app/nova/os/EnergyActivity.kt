package app.nova.os

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/** NØVA Energy: Reichweite groß, Batterie und Tank als Ringe, Details als Zeilen. */
class EnergyActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Energie")
        val runtime = NovaRuntime.get(this)
        val e = runtime.energy()
        val landscape = NovaUi.isLandscape(this)

        val top = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val range = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        range.addView(NovaUi.text(this, "Reichweite gesamt", 18f, NovaUi.GRAPHITE))
        val number = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            addView(NovaUi.numeral(context, e.totalRangeKm?.toInt()?.toString() ?: "–", 132f))
            addView(NovaUi.text(context, "km", 30f, NovaUi.GRAPHITE, face = NovaUi.LIGHT).apply {
                setPadding(NovaUi.dp(context, 12), 0, 0, NovaUi.dp(context, 22))
            })
        }
        range.addView(number)
        top.addView(range, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).takeIf { landscape }
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val rings = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            if (!landscape) setPadding(0, NovaUi.dp(context, 24), 0, 0)
        }
        rings.addView(gauge("Batterie", R.drawable.ic_battery, e.socPercent, NovaUi.POLAR, 0))
        rings.addView(gauge("Tank", R.drawable.ic_fuel, e.fuelPercent, NovaUi.INK, 120),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = NovaUi.dp(this@EnergyActivity, 32)
            })
        top.addView(rings)
        content.addView(top)

        val details = NovaUi.section(this)
        val rows = listOf(
            NovaUi.row(this, R.drawable.ic_bolt, "Elektrisch", NovaUi.format(e.electricRangeKm, "km")),
            NovaUi.row(this, R.drawable.ic_fuel, "Mit Kraftstoff", NovaUi.format(e.fuelRangeKm, "km")),
            NovaUi.row(this, R.drawable.ic_car, "Antrieb", NovaLabels.mode(e.mode)),
            NovaUi.row(this, R.drawable.ic_plug, "Laden", if (e.charging) "lädt" else "nicht angeschlossen"),
        )
        rows.forEachIndexed { i, row ->
            if (i > 0) details.addView(NovaUi.hairline(this))
            details.addView(row)
        }
        content.addView(details, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        val hints = runtime.energyHints()
        val hintSection = NovaUi.section(this)
        if (hints.isEmpty()) {
            hintSection.addView(NovaUi.row(this, R.drawable.ic_check, "Alles im grünen Bereich", ""))
        } else {
            hints.forEach { hintSection.addView(NovaUi.row(this, R.drawable.ic_warning, NovaLabels.hint(it), "", NovaUi.AMBER)) }
        }
        content.addView(hintSection, NovaUi.block(this, NovaUi.GAP_DP))
    }

    /** Ringanzeige mit Symbol und Prozent in der Mitte, Beschriftung darunter. */
    private fun gauge(label: String, iconRes: Int, percent: Double?, color: Int, delayMs: Long): View {
        val size = NovaUi.dp(this, 176)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val frame = FrameLayout(this)
        val ring = RingView(this, 5f, NovaUi.SMOKE, color)
        frame.addView(ring, FrameLayout.LayoutParams(size, size))
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(NovaUi.icon(context, iconRes, 22, NovaUi.GRAPHITE))
            addView(NovaUi.numeral(context, NovaUi.format(percent, "%"), 34f).apply { setPadding(0, NovaUi.dp(context, 8), 0, 0) })
        }
        frame.addView(center, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        box.addView(frame, LinearLayout.LayoutParams(size, size))
        box.addView(NovaUi.text(this, label, 16f, NovaUi.GRAPHITE).apply { setPadding(0, NovaUi.dp(context, 12), 0, 0) })
        ring.fillTo(((percent ?: 0.0) / 100.0).toFloat(), delayMs + 150)
        return box
    }
}
