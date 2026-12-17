package app.nova.os

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import app.nova.pet.PetModeController

/**
 * NØVA Pet (Dog Mode): hält das Klima und bewertet das Risiko.
 * Die Innenraumtemperatur ist am SEAL U nicht lesbar; die Bewertung stützt sich auf
 * Außentemperatur und Fahrzeugzustand und ist bewusst vorsichtig.
 */
class PetModeActivity : Activity() {

    private lateinit var runtime: NovaRuntime
    private lateinit var ring: RingView
    private lateinit var paw: ImageView
    private lateinit var level: TextView
    private lateinit var reason: TextView
    private lateinit var toggle: LinearLayout
    private lateinit var outside: TextView
    private var lastRunning: Boolean? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Dog Mode")
        runtime = NovaRuntime.get(this)
        val landscape = NovaUi.isLandscape(this)

        val top = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val size = NovaUi.dp(this, 220)
        val gauge = FrameLayout(this)
        ring = RingView(this, 14f, NovaUi.SURFACE_2, NovaUi.GRAPHITE)
        gauge.addView(ring, FrameLayout.LayoutParams(size, size))
        paw = NovaUi.icon(this, R.drawable.ic_paw, 64, NovaUi.GRAPHITE)
        gauge.addView(paw, FrameLayout.LayoutParams(NovaUi.dp(this, 64), NovaUi.dp(this, 64), Gravity.CENTER))
        top.addView(gauge, LinearLayout.LayoutParams(size, size))

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(if (landscape) NovaUi.dp(context, 48) else 0, if (landscape) 0 else NovaUi.dp(context, 24), 0, 0)
        }
        level = NovaUi.text(this, "", 44f, NovaUi.INK, face = NovaUi.LIGHT)
        reason = NovaUi.text(this, "", 18f, NovaUi.GRAPHITE).apply { setPadding(0, NovaUi.dp(context, 10), 0, 0) }
        texts.addView(level)
        texts.addView(reason)
        toggle = NovaUi.button(this, "Dog Mode starten", filled = true, iconRes = R.drawable.ic_paw) {
            if (runtime.pet.isRunning) runtime.petStop() else runtime.petStart()
            refresh()
        }
        texts.addView(toggle, NovaUi.buttonParams(this).apply { topMargin = NovaUi.dp(this@PetModeActivity, 24) })
        top.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).takeIf { landscape }
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(top)

        val details = NovaUi.section(this)
        details.addView(NovaUi.row(this, R.drawable.ic_thermometer, "Zieltemperatur innen", NovaUi.format(PetModeController.Config().targetTempC, "°C")))
        details.addView(NovaUi.hairline(this))

        val simRow = NovaUi.row(this, R.drawable.ic_sun, "Außentemperatur (simuliert)", "")
        outside = simRow.getChildAt(simRow.childCount - 1) as TextView
        details.addView(simRow)
        val seek = SeekBar(this).apply {
            val ink = ColorStateList.valueOf(NovaUi.INK)
            progressTintList = ink
            thumbTintList = ink
            progressBackgroundTintList = ColorStateList.valueOf(NovaUi.SMOKE)
            max = MAX_C - MIN_C
            progress = ((runtime.outsideTemp() ?: 0.0).toInt() - MIN_C).coerceIn(0, max)
            contentDescription = "Außentemperatur simulieren"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    runtime.setOutsideTemp((value + MIN_C).toDouble())
                    refresh()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        details.addView(seek, NovaUi.block(this, 4).apply { bottomMargin = NovaUi.dp(this@PetModeActivity, 16) })
        details.addView(NovaUi.hairline(this))
        details.addView(NovaUi.row(this, R.drawable.ic_warning, "Innenraum am Fahrzeug nicht messbar. Tiere nie unbeaufsichtigt lassen.", ""))
        content.addView(details, NovaUi.block(this, NovaUi.SECTION_GAP_DP))

        refresh()
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(tick, TICK_MS)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun refresh() {
        val s = runtime.petStatus()
        val color = when {
            !s.running -> NovaUi.GRAPHITE
            s.level == PetModeController.Level.OK -> NovaUi.LEAF
            s.level == PetModeController.Level.WARN -> NovaUi.AMBER
            else -> NovaUi.CORAL
        }
        level.text = when {
            !s.running -> "Aus"
            s.level == PetModeController.Level.OK -> "Alles in Ordnung"
            s.level == PetModeController.Level.WARN -> "Achtung"
            else -> "Kritisch"
        }
        reason.text = when {
            !s.running -> "Hält Klima und überwacht die Lage, solange du weg bist."
            else -> s.reason ?: "Klima läuft, Bedingungen im sicheren Bereich."
        }
        ring.color = color
        paw.imageTintList = ColorStateList.valueOf(if (s.running) NovaUi.INK else NovaUi.GRAPHITE)
        if (lastRunning != s.running) {
            ring.fillTo(if (s.running) 1f else 0f)
            lastRunning = s.running
        }
        ((toggle.getChildAt(toggle.childCount - 1)) as TextView).text = if (s.running) "Dog Mode beenden" else "Dog Mode starten"
        outside.text = NovaUi.format(runtime.outsideTemp(), "°C")
    }

    private companion object {
        const val TICK_MS = 30_000L
        const val MIN_C = -20
        const val MAX_C = 45
    }
}
