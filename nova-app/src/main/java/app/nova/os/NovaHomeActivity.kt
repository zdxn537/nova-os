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
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * NØVA Home – Launcher.
 *
 * Uhr und Fahrzeugstatus, CarPlay als große Fläche, darunter die NØVA-Funktionen als
 * Ring-Symbole. Beim Kaltstart einmal das Intro: der Ø-Ring zeichnet sich, der Strich
 * schneidet hindurch, dann erscheint der Startbildschirm. Native Views, nur einmalige
 * Animationen (Alpha, Scale, Translation), keine Dauerschleifen.
 */
class NovaHomeActivity : Activity() {

    private val tileValues = mutableMapOf<Tile, TextView>()
    private lateinit var dateView: TextView
    private lateinit var statusView: TextView
    private val dateFormat = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = updateDate()
    }

    private enum class Tile(val title: String, val icon: Int, val target: Class<out Activity>) {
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

        if (!introShown && savedInstanceState == null && NovaMotion.enabled(this)) {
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
    }

    override fun onPause() {
        unregisterReceiver(timeReceiver)
        super.onPause()
    }

    private fun buildPage(): LinearLayout {
        val landscape = NovaUi.isLandscape(this)
        val pad = dp(NovaUi.SCREEN_PAD_DP)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(28), pad, dp(24))
            addView(buildHeader())
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(buildCarPlay(landscape))
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(buildTiles(landscape))
        }
    }

    private fun buildHeader(): View = FrameLayout(this).apply {

        val clockColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        clockColumn.addView(TextClock(context).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 112f
            setTextColor(NovaUi.INK)
            typeface = NovaUi.THIN
            fontFeatureSettings = "tnum"
            includeFontPadding = false
            letterSpacing = -0.02f
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        dateView = NovaUi.text(context, "", 20f, NovaUi.GRAPHITE, face = NovaUi.LIGHT).apply { setPadding(dp(4), dp(4), 0, 0) }
        clockColumn.addView(dateView)
        addView(clockColumn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.TOP))

        val side = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        side.addView(NovaLogoView(context, 0.075f), LinearLayout.LayoutParams(dp(44), dp(44)).apply { gravity = Gravity.END })
        statusView = NovaUi.text(context, "", 18f, NovaUi.INK, face = NovaUi.LIGHT).apply {
            fontFeatureSettings = "tnum"
            setPadding(0, dp(20), 0, 0)
            gravity = Gravity.END
        }
        side.addView(statusView)
        side.addView(NovaUi.status(context, "Simulator", NovaUi.AMBER).apply {
            (this as LinearLayout).gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(6))
        })
        addView(side, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.TOP))
    }

    private fun buildCarPlay(landscape: Boolean): View {
        val height = dp(if (landscape) 156 else 180)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = NovaUi.rounded(NovaUi.INK, dp(32))
            setPadding(dp(36), 0, dp(32), 0)
            contentDescription = "CarPlay starten"
            NovaUi.pressable(this) { launchCarPlay() }

            addView(NovaUi.icon(context, R.drawable.ic_carplay, 44, Color.BLACK))
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), 0, 0, 0)
                addView(NovaUi.text(context, "CarPlay", 34f, Color.BLACK, face = NovaUi.MEDIUM))
                addView(NovaUi.text(context, "iPhone verbinden und loslegen", 17f, Color.parseColor("#55555B")).apply {
                    setPadding(0, dp(6), 0, 0)
                })
            }
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(FrameLayout(context).apply {
                background = NovaUi.circle(Color.BLACK)
                addView(NovaUi.icon(context, R.drawable.ic_play, 26, NovaUi.INK), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(68), dp(68)))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
        }
    }

    private fun buildTiles(landscape: Boolean): View {
        val tiles = Tile.entries
        val columns = if (landscape) tiles.size else 3
        val cell = (resources.displayMetrics.widthPixels - 2 * dp(NovaUi.SCREEN_PAD_DP)) / columns
        val grid = GridLayout(this).apply { columnCount = columns }
        for (tile in tiles) {
            val value = NovaUi.text(this, "", 15f, NovaUi.GRAPHITE).apply {
                gravity = Gravity.CENTER
                fontFeatureSettings = "tnum"
                setPadding(0, dp(4), 0, 0)
            }
            tileValues[tile] = value
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(12), 0, dp(12))
                contentDescription = tile.title
                addView(NovaUi.ringIcon(context, tile.icon, 72))
                addView(NovaUi.text(context, tile.title, 17f, NovaUi.INK).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(14), 0, 0)
                })
                addView(value)
                NovaUi.pressable(this) { startActivity(Intent(context, tile.target)) }
            }
            grid.addView(box, GridLayout.LayoutParams().apply { width = cell })
        }
        return grid
    }

    private fun refresh() {
        val runtime = NovaRuntime.get(this)
        val e = runtime.energy()
        val outside = runtime.outsideTemp()
        statusView.text = buildString {
            if (outside != null) append(NovaUi.format(outside, "°C")).append("     ")
            append(NovaUi.format(e.totalRangeKm, "km"))
        }
        tileValues[Tile.ENERGY]?.text = NovaUi.format(e.socPercent, "%")
        tileValues[Tile.PROFILES]?.text = "${runtime.profiles.all.size} Profile"
        tileValues[Tile.AUTOMATIONS]?.text = "${runtime.automations.size} Abläufe"
        tileValues[Tile.PET]?.text = if (runtime.pet.isRunning) "aktiv" else "aus"
        tileValues[Tile.APPS]?.text = "alle Apps"
        tileValues[Tile.SYSTEM]?.text = BuildInfo.versionName(this)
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

        val parts = (0 until page.childCount).map { page.getChildAt(it) }.filter { it.layoutParams.height != 0 }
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
