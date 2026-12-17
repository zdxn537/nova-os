package app.nova.os

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import app.nova.os.update.UpdateWatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * NØVA Home – Launcher.
 *
 * Statusleiste, links das Fahrzeug mit Reichweite, rechts CarPlay und zwei Karten, unten
 * ein Dock mit den NØVA-Funktionen und dem Klimaregler. Beim Kaltstart einmal das Intro: der Ø-Ring zeichnet sich, der Strich
 * schneidet hindurch, dann erscheint der Startbildschirm. Native Views, nur einmalige
 * Animationen (Alpha, Scale, Translation), keine Dauerschleifen.
 */
class NovaHomeActivity : Activity() {

    private lateinit var rangeView: TextView
    private lateinit var rangeDetail: TextView
    private lateinit var batteryBar: CapsuleBar
    private lateinit var batteryPill: TextView
    private lateinit var outsideView: TextView
    private lateinit var parkState: TextView
    private lateinit var climateCardValue: TextView
    private lateinit var climateCardDetail: TextView
    private lateinit var automationCardValue: TextView
    private lateinit var automationCardDetail: TextView
    private lateinit var dockTemp: TextView
    private lateinit var dateView: TextView
    private lateinit var updatePill: View
    private val dateFormat = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = updateDate()
    }

    /** Funktionen im Dock, links und rechts vom Klimaregler. */
    private enum class Feature(val title: String, val icon: Int, val target: Class<out Activity>) {
        ENERGY("Energie", R.drawable.ic_bolt, EnergyActivity::class.java),
        PROFILES("Komfort", R.drawable.ic_tune, ProfilesActivity::class.java),
        AUTOMATIONS("Automationen", R.drawable.ic_sparkle, AutomationsActivity::class.java),
        PET("Dog Mode", R.drawable.ic_paw, PetModeActivity::class.java),
        APPS("Apps", R.drawable.ic_apps, AppsActivity::class.java),
        SYSTEM("System", R.drawable.ic_chip, SystemActivity::class.java),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(NovaUi.BG) }
        val page = buildPage()
        root.addView(page, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        if (!introShown && savedInstanceState == null && NovaMotion.enabled(this) && NovaSettings(this).introEnabled) {
            introShown = true
            playIntro(root, page)
        }
    }

    override fun onResume() {
        super.onResume()
        updateDate()
        registerReceiver(timeReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        })
        refresh()
        showUpdate(UpdateWatcher.pending(this))
        UpdateWatcher.checkIfDue(this) { showUpdate(it) }
    }

    /** Hinweis in der Statusleiste, wenn eine neuere Version bereitliegt. */
    private fun showUpdate(tag: String?) {
        updatePill.visibility = if (tag == null) View.GONE else View.VISIBLE
        if (tag != null) {
            val label = (updatePill as LinearLayout).getChildAt(1) as TextView
            label.text = "Update ${tag.removePrefix("v")}"
        }
    }

    override fun onPause() {
        unregisterReceiver(timeReceiver)
        super.onPause()
    }

    /**
     * Aufbau wie im Fahrzeug: oben Statusleiste, in der Mitte links das Auto mit Reichweite,
     * rechts CarPlay und zwei Karten, unten das Dock mit Funktionen und Klimaregler.
     */
    private fun buildPage(): LinearLayout {
        val landscape = NovaUi.isLandscape(this)
        val pad = dp(32)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(20), pad, dp(20))
            addView(buildStatusBar())
            val main = LinearLayout(context).apply {
                orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                setPadding(0, dp(16), 0, dp(20))
            }
            if (landscape) {
                main.addView(buildVehicle(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.1f))
                main.addView(buildCards(), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(28) })
            } else {
                main.addView(buildVehicle(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                main.addView(buildCards(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(20) })
            }
            addView(main, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(buildDock(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)))
        }
    }

    private fun buildStatusBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextClock(context).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 24f
            setTextColor(NovaUi.INK)
            typeface = NovaUi.MEDIUM
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        dateView = NovaUi.text(context, "", 17f, NovaUi.GRAPHITE).apply { setPadding(dp(16), 0, 0, 0) }
        addView(dateView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        outsideView = NovaUi.text(context, "", 17f, NovaUi.INK).apply {
            fontFeatureSettings = "tnum"
            setPadding(0, 0, dp(16), 0)
        }
        addView(outsideView)
        updatePill = NovaUi.pill(context, "Update", NovaUi.ACCENT).apply {
            visibility = View.GONE
            contentDescription = "Update verfügbar"
            NovaUi.pressable(this) { startActivity(Intent(context, SystemActivity::class.java)) }
        }
        addView(updatePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(10)
        })
        addView(NovaUi.pill(context, "Simulator", NovaUi.AMBER))
        val battery = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = NovaUi.rounded(NovaUi.SURFACE_2, dp(18))
            setPadding(dp(14), dp(7), dp(16), dp(7))
            addView(NovaUi.icon(context, R.drawable.ic_battery, 20, NovaUi.LEAF))
            batteryPill = NovaUi.text(context, "", 15f, NovaUi.INK).apply {
                fontFeatureSettings = "tnum"
                setPadding(dp(8), 0, 0, 0)
            }
            addView(batteryPill)
        }
        addView(battery, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(10)
        })
    }

    /**
     * Linke Hälfte: das eigene Fahrzeug wie im Showroom, so groß wie möglich; Reichweite,
     * Batteriebalken und Parkstatus liegen oben links darüber.
     */
    private fun buildVehicle(): View = FrameLayout(this).apply {
        contentDescription = "Energie"
        NovaUi.pressable(this) { startActivity(Intent(context, EnergyActivity::class.java)) }

        addView(ImageView(context).apply {
            setImageResource(R.drawable.car_photo)
            scaleType = ImageView.ScaleType.FIT_END
            contentDescription = null
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            topMargin = dp(112) // unter der Reichweite, damit nichts das Dach überdeckt
        })

        // Reichweite groß, daneben Aufteilung, Batteriebalken und Parkstatus.
        val info = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val range = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            rangeView = NovaUi.numeral(context, "", 84f)
            addView(rangeView)
            addView(NovaUi.text(context, "km", 26f, NovaUi.GRAPHITE, face = NovaUi.LIGHT).apply {
                setPadding(dp(10), 0, 0, dp(14))
            })
        }
        info.addView(range)
        val side = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), 0, 0, dp(18))
        }
        rangeDetail = NovaUi.text(context, "", 16f, NovaUi.GRAPHITE)
        side.addView(rangeDetail)
        batteryBar = CapsuleBar(context)
        side.addView(batteryBar, LinearLayout.LayoutParams(dp(220), dp(6)).apply { topMargin = dp(12) })
        parkState = NovaUi.text(context, "", 15f, NovaUi.GRAPHITE).apply { setPadding(0, dp(10), 0, 0) }
        side.addView(parkState)
        info.addView(side)
        addView(info, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
    }

    /** Rechte Hälfte: CarPlay als Hauptkarte, darunter Klima und Automationen. */
    private fun buildCards(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(buildCarPlay(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val climate = smallCard(R.drawable.ic_thermometer, NovaUi.TILE_COMFORT, "Klima", ProfilesActivity::class.java)
        climateCardValue = climate.second
        climateCardDetail = climate.third
        val automations = smallCard(R.drawable.ic_sparkle, NovaUi.TILE_AUTOMATION, "Automationen", AutomationsActivity::class.java)
        automationCardValue = automations.second
        automationCardDetail = automations.third
        row.addView(climate.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        row.addView(automations.first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(16) })
        addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)).apply { topMargin = dp(16) })
    }

    private fun buildCarPlay(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = NovaUi.rounded(NovaUi.SURFACE, dp(28))
        setPadding(dp(32), dp(30), dp(30), dp(28))
        contentDescription = "CarPlay starten"
        NovaUi.pressable(this) { launchCarPlay() }

        addView(NovaUi.tile(context, R.drawable.ic_carplay, 64, NovaUi.INK).apply {
            ((getChildAt(0) as ImageView)).imageTintList = android.content.res.ColorStateList.valueOf(Color.BLACK)
        })
        addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(NovaUi.text(context, "CarPlay", 34f, NovaUi.INK, face = NovaUi.MEDIUM))
                addView(NovaUi.text(context, "iPhone verbinden und loslegen", 17f, NovaUi.GRAPHITE).apply { setPadding(0, dp(6), 0, 0) })
            }
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(FrameLayout(context).apply {
                background = NovaUi.circle(NovaUi.ACCENT)
                addView(NovaUi.icon(context, R.drawable.ic_play, 26, Color.WHITE), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(64), dp(64)))
        }
        addView(bottom)
    }

    /** Kleine Karte: Kachel, Titel, großer Wert, Detail. Liefert Karte, Wert- und Detailtext. */
    private fun smallCard(icon: Int, color: Int, title: String, target: Class<out Activity>): Triple<View, TextView, TextView> {
        val value = NovaUi.text(this, "", 28f, NovaUi.INK, face = NovaUi.LIGHT).apply { fontFeatureSettings = "tnum" }
        val detail = NovaUi.text(this, "", 15f, NovaUi.GRAPHITE).apply { setPadding(0, dp(2), 0, 0) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NovaUi.rounded(NovaUi.SURFACE, dp(24))
            setPadding(dp(22), dp(20), dp(22), dp(18))
            contentDescription = title
            val head = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(NovaUi.tile(context, icon, 32, color))
                addView(NovaUi.text(context, title, 16f, NovaUi.GRAPHITE, bold = true).apply { setPadding(dp(12), 0, 0, 0) })
            }
            addView(head)
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(value)
            addView(detail)
            NovaUi.pressable(this) { startActivity(Intent(context, target)) }
        }
        return Triple(card, value, detail)
    }

    /** Dock: drei Funktionen, Klimaregler in der Mitte, drei Funktionen. */
    private fun buildDock(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = NovaUi.rounded(NovaUi.SURFACE, dp(28))
        setPadding(dp(12), 0, dp(12), 0)
        val features = Feature.entries
        features.take(3).forEach { addView(dockButton(it), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)) }
        // Klimaregler behält seine Breite; die Funktionen teilen sich den Rest.
        addView(climateControl(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
        })
        features.drop(3).forEach { addView(dockButton(it), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)) }
    }

    private fun dockButton(feature: Feature): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        contentDescription = feature.title
        addView(NovaUi.icon(context, feature.icon, 28))
        // Im Hochformat reicht die Breite nicht für Beschriftungen; das Symbol trägt allein.
        if (NovaUi.isLandscape(context)) {
            addView(NovaUi.text(context, feature.title, 13f, NovaUi.GRAPHITE).apply { setPadding(0, dp(6), 0, 0) })
        }
        NovaUi.pressable(this) { startActivity(Intent(context, feature.target)) }
    }

    /** Wunschtemperatur wie im Fahrzeug: Pfeile links und rechts, Wert in der Mitte. */
    private fun climateControl(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        fun arrow(right: Boolean, label: String) = FrameLayout(context).apply {
            addView(NovaUi.icon(context, R.drawable.ic_chevron_left, 28).apply { if (right) rotation = 180f },
                FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
            contentDescription = label
            NovaUi.pressable(this) { changeTemperature(if (right) 0.5 else -0.5) }
        }
        val arrowSize = dp(if (NovaUi.isLandscape(context)) 64 else 44)
        addView(arrow(false, "Kälter"), LinearLayout.LayoutParams(arrowSize, dp(64)))
        dockTemp = NovaUi.text(context, "", 30f, NovaUi.INK, face = NovaUi.LIGHT).apply {
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER
            minWidth = dp(if (NovaUi.isLandscape(context)) 120 else 92)
        }
        addView(dockTemp)
        addView(arrow(true, "Wärmer"), LinearLayout.LayoutParams(arrowSize, dp(64)))
    }

    private fun changeTemperature(delta: Double) {
        NovaRuntime.get(this).adjustClimate(delta)
        refresh()
    }

    private fun refresh() {
        val runtime = NovaRuntime.get(this)
        val e = runtime.energy()
        rangeView.text = e.totalRangeKm?.toInt()?.toString() ?: "–"
        rangeDetail.text = "${NovaUi.format(e.electricRangeKm, "km")} elektrisch, ${NovaUi.format(e.fuelRangeKm, "km")} Kraftstoff"
        batteryBar.fraction = ((e.socPercent ?: 0.0) / 100.0).toFloat()
        batteryPill.text = NovaUi.format(e.socPercent, "%")
        outsideView.text = runtime.outsideTemp()?.let { NovaUi.format(it, "°C") } ?: ""
        parkState.text = if (e.charging) "Geparkt, lädt" else "Geparkt"

        val target = runtime.climateTarget()
        val temp = target?.let { String.format(Locale.GERMANY, "%.1f°", it) } ?: "–"
        dockTemp.text = temp
        climateCardValue.text = temp
        climateCardDetail.text = if (runtime.actuatorState("climate.power") == app.nova.automation.SignalValue.Bool(true)) "Klima an" else "Klima aus"

        val enabled = runtime.automations.count { runtime.isEnabled(it) }
        automationCardValue.text = "$enabled von ${runtime.automations.size}"
        val last = runtime.executions.entries.firstOrNull()
        automationCardDetail.text = if (last == null) "eingeschaltet" else
            "zuletzt " + (runtime.automations.firstOrNull { it.id == last.automationId }?.name ?: last.automationId)
    }

    /**
     * Intro (≈1,6 s, einmal pro Prozess): Ø zeichnet sich, Schriftzug blendet ein, Overlay
     * blendet aus, Startbildschirm hebt sich in drei Staffeln. Tippen überspringt.
     */
    private fun playIntro(root: FrameLayout, page: LinearLayout) {
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(NovaUi.BG)
            isClickable = true
        }
        val logo = NovaLogoView(this).apply { progress = 0f }
        overlay.addView(logo, LinearLayout.LayoutParams(dp(132), dp(132)))
        val word = NovaUi.text(this, "NØVA", 30f, NovaUi.INK, face = NovaUi.LIGHT).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.9f
            alpha = 0f
            setPadding(0, dp(28), 0, 0)
        }
        overlay.addView(word)
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val parts = (0 until page.childCount).map { page.getChildAt(it) }
        parts.forEach { it.alpha = 0f; it.translationY = dp(28).toFloat() }

        val reveal = Runnable {
            overlay.animate().alpha(0f).setDuration(380).withLayer().withEndAction { root.removeView(overlay) }.start()
            parts.forEachIndexed { index, view ->
                view.animate().alpha(1f).translationY(0f).setStartDelay(80L * index).setDuration(520)
                    .setInterpolator(NovaMotion.EASE_OUT).withLayer().start()
            }
        }
        overlay.setOnClickListener {
            overlay.removeCallbacks(reveal)
            reveal.run()
        }

        // Zeitleiste ab dem ersten gezeichneten Bild, nicht ab onCreate: beim Kaltstart auf dem
        // SD665 vergeht bis dahin spürbar Zeit, sonst liefe das Intro teilweise unsichtbar ab.
        overlay.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                overlay.viewTreeObserver.removeOnPreDrawListener(this)
                android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1000
                    interpolator = NovaMotion.EASE_OUT
                    addUpdateListener { logo.progress = it.animatedValue as Float }
                    start()
                }
                word.animate().alpha(1f).setStartDelay(550).setDuration(500).setInterpolator(NovaMotion.EASE_OUT)
                    .setUpdateListener { word.letterSpacing = 0.9f - 0.55f * it.animatedFraction }.start()
                overlay.postDelayed(reveal, 1250)
                return true
            }
        })

    }

    private fun updateDate() {
        dateView.text = dateFormat.format(Date())
    }

    private fun launchCarPlay() {
        for (pkg in DIPLAY_PACKAGES) {
            val intent = packageManager.getLaunchIntentForPackage(pkg) ?: continue
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        Toast.makeText(this, "DiPlay ist nicht installiert.", Toast.LENGTH_LONG).show()
    }

    private fun dp(value: Int) = NovaUi.dp(this, value)

    companion object {
        /** Release-Package und Debug-Variante (hudtest-Suffix) der DiPlay-App. */
        private val DIPLAY_PACKAGES = listOf("com.shihab.diplay", "com.shihab.diplay.hudtest")

        /** Intro nur beim ersten Start des Prozesses, nicht bei jeder Rückkehr. */
        private var introShown = false

        /** Nur für Tests. */
        internal fun resetIntroForTest(shown: Boolean) {
            introShown = shown
        }
    }
}
