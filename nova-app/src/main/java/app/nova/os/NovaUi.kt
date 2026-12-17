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
 * Leitidee ist das Ø: Symbole sitzen in Ringen, Messwerte erscheinen als Ringanzeigen.
 * Native Views ohne Bibliotheken (Performance-Vorgabe Snapdragon 665). Maße in dp.
 */
object NovaUi {
    // Farben
    val BG: Int = Color.BLACK
    val INK: Int = Color.parseColor("#F2F2F4")
    val GRAPHITE: Int = Color.parseColor("#8C8C93")
    val SMOKE: Int = Color.parseColor("#26262A")
    val SURFACE: Int = Color.parseColor("#121214")
    val POLAR: Int = Color.parseColor("#A8D8FF")
    val LEAF: Int = Color.parseColor("#5BD68A")
    val AMBER: Int = Color.parseColor("#FFC94D")
    val CORAL: Int = Color.parseColor("#FF5A4E")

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
    const val SECTION_GAP_DP = 40
    const val SCREEN_PAD_DP = 40
    const val BUTTON_HEIGHT_DP = 52
    const val ROW_ICON_DP = 48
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

    /** Große Zahl in Thin mit festen Ziffernbreiten (Uhr, Reichweite). */
    fun numeral(context: Context, value: CharSequence, sizeSp: Float, color: Int = INK) =
        text(context, value, sizeSp, color, face = THIN).apply { fontFeatureSettings = "tnum" }

    fun icon(context: Context, res: Int, sizeDp: Int = 24, tint: Int = INK) = ImageView(context).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
    }

    /** Symbol in einem dünnen Ring – das wiederkehrende Ø-Motiv. */
    fun ringIcon(context: Context, res: Int, ringDp: Int = 56, tint: Int = INK, ring: Int = SMOKE): FrameLayout =
        FrameLayout(context).apply {
            background = circle(Color.TRANSPARENT, ring, dp(context, 1))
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
            setBackgroundColor(BG)
            setPadding(pad, dp(activity, 28), pad, 0)
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = ringIcon(activity, R.drawable.ic_chevron_left, 52).apply {
            contentDescription = "Zurück"
            pressable(this) { activity.finish() }
        }
        header.addView(back)
        header.addView(
            text(activity, title, 36f, INK, face = LIGHT).apply { setPadding(dp(activity, 20), 0, 0, 0) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(status(activity, "Simulator", AMBER))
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
            addView(content, FrameLayout.LayoutParams(minOf(maxWidth, available), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        activity.setContentView(root)
        return content
    }

    /** Abschnitt ohne Kasten: Titel, darunter die Zeilen, getrennt durch Haarlinien. */
    fun section(context: Context, title: String? = null): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        if (title != null) {
            addView(text(context, title, 15f, GRAPHITE).apply { setPadding(0, 0, 0, dp(context, 8)) })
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
            val fg = if (filled) BG else INK
            background = if (filled) rounded(INK, h / 2) else rounded(Color.TRANSPARENT, h / 2, SMOKE, dp(context, 1))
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
