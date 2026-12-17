package app.nova.os

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Gestaltung von NØVA: Farben, Schrift, Maße und Grundelemente.
 *
 * Linie „Tesla × Apple“: reines Schwarz, darauf ruhige, abgerundete Karten in zwei
 * Grautönen; Symbole in abgerundeten Kacheln; Titel in Medium, große Zahlen in Light.
 * Farbe nur mit Bedeutung: Blau für die Hauptaktion, Grün für Batterie und „an“,
 * Gelb und Rot für Hinweise. Native Views ohne Bibliotheken (Snapdragon 665). Maße in dp.
 */
object NovaUi {
    // Farben
    val BG: Int = Color.BLACK
    val INK: Int = Color.parseColor("#F5F5F7")
    val GRAPHITE: Int = Color.parseColor("#8E8E93")
    /** Trennlinien und Spuren. */
    val SMOKE: Int = Color.parseColor("#38383A")
    /** Karten. */
    val SURFACE: Int = Color.parseColor("#1C1C1E")
    /** Erhöhte Flächen auf Karten: Knöpfe, Kacheln. */
    val SURFACE_2: Int = Color.parseColor("#2C2C2E")
    /** Hauptaktion (Tesla-Blau). */
    val ACCENT: Int = Color.parseColor("#3E6AE1")
    val LEAF: Int = Color.parseColor("#30D158")
    val AMBER: Int = Color.parseColor("#FFD60A")
    val CORAL: Int = Color.parseColor("#FF453A")
    /** Batterie: dasselbe Grün wie „an“, wie in der Fahrzeuganzeige. */
    val POLAR: Int get() = LEAF

    // Kachelfarben der Funktionen (gedeckt, auf Schwarz gut lesbar)
    val TILE_ENERGY: Int = Color.parseColor("#30D158")
    val TILE_COMFORT: Int = Color.parseColor("#FF9F0A")
    val TILE_AUTOMATION: Int = Color.parseColor("#5E5CE6")
    val TILE_PET: Int = Color.parseColor("#AC8E68")
    val TILE_APPS: Int = Color.parseColor("#0A84FF")
    val TILE_SYSTEM: Int = Color.parseColor("#636366")

    // Ältere Namen, damit bestehende Aufrufe weiter passen.
    val PRIMARY: Int get() = INK
    val SECONDARY: Int get() = GRAPHITE
    val TERTIARY: Int get() = GRAPHITE
    val OK: Int get() = LEAF
    val WARN: Int get() = AMBER
    val CRITICAL: Int get() = CORAL
    val CARD_BORDER: Int get() = SMOKE

    // Schrift
    val THIN: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    // Maße
    const val GAP_DP = 16
    const val SECTION_GAP_DP = 28
    const val SCREEN_PAD_DP = 40
    const val BUTTON_HEIGHT_DP = 52
    const val ROW_ICON_DP = 48
    const val CARD_RADIUS_DP = 22
    const val CARD_PAD_DP = 22
    /** Lesbare Zeilenbreite: Inhalt wird auf breiten Displays nicht über die volle Breite gezogen. */
    const val CONTENT_MAX_DP = 1040

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    fun isLandscape(context: Context): Boolean =
        context.resources.displayMetrics.widthPixels > context.resources.displayMetrics.heightPixels

    fun rounded(color: Int, radiusPx: Int, strokeColor: Int? = null, strokePx: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx.toFloat()
        if (strokeColor != null) setStroke(strokePx, strokeColor)
    }

    fun circle(fill: Int, strokeColor: Int? = null, strokePx: Int = 0) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (strokeColor != null) setStroke(strokePx, strokeColor)
    }

    fun text(
        context: Context,
        value: CharSequence,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        face: Typeface? = null,
    ) = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        typeface = face ?: if (bold) MEDIUM else REGULAR
        includeFontPadding = false
        setLineSpacing(0f, 1.25f)
        // Standard WRAP_CONTENT: in vertikalen LinearLayouts sonst MATCH_PARENT, was Texte
        // auf die Breite des breitesten festen Nachbarn zwingt und Zentrierung bricht.
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** Große Zahl in Light mit festen Ziffernbreiten (Uhr, Reichweite). */
    fun numeral(context: Context, value: CharSequence, sizeSp: Float, color: Int = INK) =
        text(context, value, sizeSp, color, face = LIGHT).apply {
            fontFeatureSettings = "tnum"
            letterSpacing = -0.02f
        }

    /** Karte: abgerundete Fläche, Inhalt vertikal. */
    fun card(context: Context, padDp: Int = CARD_PAD_DP): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(SURFACE, dp(context, CARD_RADIUS_DP))
        setPadding(dp(context, padDp), dp(context, padDp / 2), dp(context, padDp), dp(context, padDp / 2))
    }

    /** Symbol in farbiger, abgerundeter Kachel (wie App-Symbole), Glyphe weiß. */
    fun tile(context: Context, res: Int, sizeDp: Int, fill: Int): FrameLayout = FrameLayout(context).apply {
        background = rounded(fill, dp(context, sizeDp) * 27 / 100)
        val glyph = sizeDp * 55 / 100
        addView(icon(context, res, glyph, Color.WHITE), FrameLayout.LayoutParams(dp(context, glyph), dp(context, glyph), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
    }

    fun icon(context: Context, res: Int, sizeDp: Int = 24, tint: Int = INK) = ImageView(context).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
    }

    /** Kachelfarbe je Symbol, wie die farbigen Symbole in den iOS-Einstellungen. */
    fun tileColor(res: Int): Int? = when (res) {
        R.drawable.ic_snowflake, R.drawable.ic_defog -> Color.parseColor("#64D2FF")
        R.drawable.ic_sun -> Color.parseColor("#FF9F0A")
        R.drawable.ic_moon -> TILE_AUTOMATION
        R.drawable.ic_rain, R.drawable.ic_person -> TILE_APPS
        R.drawable.ic_thermometer -> Color.parseColor("#FF6961")
        R.drawable.ic_sunroof -> Color.parseColor("#FFB340")
        R.drawable.ic_exit, R.drawable.ic_car -> TILE_SYSTEM
        R.drawable.ic_power, R.drawable.ic_bolt -> TILE_ENERGY
        R.drawable.ic_tune -> TILE_COMFORT
        R.drawable.ic_sparkle -> TILE_AUTOMATION
        R.drawable.ic_paw -> TILE_PET
        else -> null
    }

    /** Symbol auf neutraler, abgerundeter Kachel; [ring] ist die Kachelfarbe. */
    fun ringIcon(context: Context, res: Int, ringDp: Int = 56, tint: Int = INK, ring: Int = SURFACE_2): FrameLayout =
        FrameLayout(context).apply {
            background = rounded(ring, dp(context, ringDp) * 27 / 100)
            val iconSize = ringDp * 3 / 7
            addView(
                icon(context, res, iconSize, tint),
                FrameLayout.LayoutParams(dp(context, iconSize), dp(context, iconSize), Gravity.CENTER),
            )
            layoutParams = LinearLayout.LayoutParams(dp(context, ringDp), dp(context, ringDp))
        }

    /** Kleiner Statuspunkt mit Text, z. B. „Freischaltung nötig“. */
    fun status(context: Context, label: String, color: Int): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(View(context).apply { background = circle(color) }, LinearLayout.LayoutParams(dp(context, 8), dp(context, 8)))
        addView(text(context, label, 14f, GRAPHITE).apply { setPadding(dp(context, 8), 0, 0, 0) })
    }

    /** Status als Kapsel: Punkt und Text auf erhöhter Fläche, z. B. „Simulator“. */
    fun pill(context: Context, label: String, color: Int): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(SURFACE_2, dp(context, 18))
        setPadding(dp(context, 14), dp(context, 8), dp(context, 16), dp(context, 8))
        addView(View(context).apply { background = circle(color) }, LinearLayout.LayoutParams(dp(context, 8), dp(context, 8)))
        addView(text(context, label, 15f, INK).apply { setPadding(dp(context, 8), 0, 0, 0) })
    }

    // Für bestehende Aufrufe: Badge wird zum Statuspunkt.
    fun badge(context: Context, label: String, color: Int): View = status(context, label, color)

    /**
     * Bildschirmgerüst: Zurück-Ring, Titel in Light, Simulator-Hinweis. Darunter ein
     * scrollbarer Inhalt mit begrenzter Lesebreite. Liefert den Inhaltscontainer.
     */
    fun screen(activity: Activity, title: String): LinearLayout {
        val pad = dp(activity, SCREEN_PAD_DP)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(BG)
            setPadding(pad, dp(activity, 28), pad, 0)
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = FrameLayout(activity).apply {
            background = circle(SURFACE_2)
            addView(icon(activity, R.drawable.ic_chevron_left, 26), FrameLayout.LayoutParams(dp(activity, 26), dp(activity, 26), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(activity, 52), dp(activity, 52))
            contentDescription = "Zurück"
            pressable(this) { activity.finish() }
        }
        header.addView(back)
        header.addView(
            text(activity, title, 34f, INK, face = MEDIUM).apply {
                setPadding(dp(activity, 20), 0, 0, 0)
                letterSpacing = -0.01f
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(pill(activity, "Simulator", AMBER))
        val maxWidth = dp(activity, CONTENT_MAX_DP)
        val available = activity.resources.displayMetrics.widthPixels - 2 * pad
        root.addView(header, LinearLayout.LayoutParams(minOf(maxWidth, available), ViewGroup.LayoutParams.WRAP_CONTENT))

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(activity, 32), 0, dp(activity, SCREEN_PAD_DP))
        }
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content, FrameLayout.LayoutParams(minOf(maxWidth, available), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        activity.setContentView(root)
        return content
    }

    /** Abschnitt als Karte: Titel oben in der Karte, darunter Zeilen mit Haarlinien. */
    fun section(context: Context, title: String? = null): LinearLayout = card(context).apply {
        if (title != null) {
            addView(text(context, title, 15f, GRAPHITE, bold = true).apply { setPadding(0, dp(context, 12), 0, dp(context, 6)) })
        }
    }

    fun hairline(context: Context): View = View(context).apply {
        setBackgroundColor(SMOKE)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    /** Zeile: Symbol, Beschriftung, Wert rechts. */
    fun row(context: Context, iconRes: Int?, label: String, value: String, valueColor: Int = INK): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(context, 60)
            if (iconRes != null) {
                addView(icon(context, iconRes, 22, GRAPHITE).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 16)
                })
            }
            addView(text(context, label, 18f, INK), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(text(context, value, 18f, valueColor).apply { fontFeatureSettings = "tnum" })
        }

    // Ältere Signatur ohne Symbol.
    fun row(context: Context, label: String, value: String, valueColor: Int = INK): View =
        row(context, null, label, value, valueColor)

    /** Pillen-Schaltfläche mit optionalem Symbol; [filled] = weiße Hauptaktion. */
    fun button(context: Context, label: String, filled: Boolean = false, iconRes: Int? = null, onClick: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val h = dp(context, BUTTON_HEIGHT_DP)
            minimumHeight = h
            setPadding(dp(context, if (iconRes != null) 20 else 26), 0, dp(context, 26), 0)
            val fg = if (filled) Color.WHITE else INK
            background = rounded(if (filled) ACCENT else SURFACE_2, h / 2)
            if (iconRes != null) {
                addView(icon(context, iconRes, 20, fg).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 10)
                })
            }
            addView(text(context, label, 17f, fg, bold = true))
            contentDescription = label
            pressable(this, onClick)
        }

    fun buttonParams(context: Context) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, BUTTON_HEIGHT_DP),
    ).apply { topMargin = dp(context, 16) }

    fun block(context: Context, topGapDp: Int = GAP_DP) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(context, topGapDp) }

    /** Druck-Feedback: kurzes Eindrücken auf 96 %, nur Scale (GPU), dann Aktion. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(view: View, onClick: () -> Unit) {
        view.isClickable = true
        view.setOnClickListener { onClick() }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
    }

    fun format(value: Double?, unit: String, decimals: Int = 0): String =
        if (value == null) "–" else String.format(java.util.Locale.GERMANY, "%.${decimals}f %s", value, unit).trim()
}
