package app.nova.os

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.min

/** Gemeinsame Bewegungsregeln: kurz, einmalig, nur wenn der Nutzer Animationen zulässt. */
object NovaMotion {
    /** Sanftes Auslaufen (Material „emphasized decelerate“). */
    val EASE_OUT = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    /** false, wenn in den Entwickleroptionen Animationen aus sind. */
    fun enabled(context: Context): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
}

/**
 * Ringanzeige: dünne Spur, darauf der Wert als Bogen ab 12 Uhr. Zeichnet nur während der
 * einmaligen Füllanimation neu; danach ruht sie.
 */
class RingView(
    context: Context,
    private val strokeDp: Float = 6f,
    trackColor: Int = NovaUi.SMOKE,
    color: Int = NovaUi.INK,
) : View(context) {

    private val stroke = strokeDp * resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        this.color = trackColor
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        this.color = color
    }
    private val bounds = RectF()
    private var shown = 0f

    var color: Int
        get() = arc.color
        set(value) {
            arc.color = value
            invalidate()
        }

    /** Füllt den Ring auf [fraction] (0..1); animiert, wenn Animationen erlaubt sind. */
    fun fillTo(fraction: Float, delayMs: Long = 0) {
        val target = fraction.coerceIn(0f, 1f)
        if (!NovaMotion.enabled(context)) {
            shown = target
            invalidate()
            return
        }
        ValueAnimator.ofFloat(shown, target).apply {
            duration = 900
            startDelay = delayMs
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val inset = stroke / 2
        val size = min(width, height).toFloat()
        val left = (width - size) / 2 + inset
        val top = (height - size) / 2 + inset
        bounds.set(left, top, left + size - stroke, top + size - stroke)
        canvas.drawArc(bounds, 0f, 360f, false, track)
        if (shown > 0f) canvas.drawArc(bounds, -90f, 360f * shown, false, arc)
    }
}

/** Füllstand als Kapsel (Batteriebalken). Füllt sich einmal, danach ruht er. */
class CapsuleBar(context: Context, trackColor: Int = NovaUi.SURFACE_2, color: Int = NovaUi.LEAF) : View(context) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = trackColor }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val rect = RectF()
    private var shown = 0f
    private var target = 0f

    var fraction: Float
        get() = target
        set(value) {
            val next = value.coerceIn(0f, 1f)
            if (next == target && shown == target) return
            target = next
            if (!NovaMotion.enabled(context)) {
                shown = target
                invalidate()
                return
            }
            ValueAnimator.ofFloat(shown, target).apply {
                duration = 700
                interpolator = NovaMotion.EASE_OUT
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }
                start()
            }
        }

    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, r, r, track)
        if (shown > 0f) {
            rect.set(0f, 0f, maxOf(height.toFloat(), width * shown), height.toFloat())
            canvas.drawRoundRect(rect, r, r, fill)
        }
    }
}

/**
 * Verlaufskurve für Prozentwerte (0–100) über ein Zeitfenster, z. B. Batterie und Tank der
 * letzten 24 Stunden. Haarlinien bei 0, 50 und 100 %, Ladezeiten als blauer Strich am Boden.
 * Die Kurve wird einmal von links aufgedeckt und ruht danach; Pfade entstehen nur bei
 * Größenänderung, nicht pro Bild.
 */
class TrendView(context: Context) : View(context) {

    /** Eine Linie: Zeitpunkte in ms, Werte in Prozent; null unterbricht die Linie. */
    class Series(val points: List<Pair<Long, Double?>>, val color: Int, val strokeDp: Float)

    private val density = resources.displayMetrics.density
    private var series: List<Series> = emptyList()
    private var charging: List<LongRange> = emptyList()
    private var fromMs = 0L
    private var toMs = 1L
    private var paths: List<Pair<android.graphics.Path, Paint>> = emptyList()
    private var shown = 1f

    private val grid = Paint().apply {
        color = NovaUi.SMOKE
        strokeWidth = density
    }
    private val chargePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = NovaUi.ACCENT
        strokeWidth = 3 * density
        strokeCap = Paint.Cap.ROUND
    }

    fun setData(series: List<Series>, charging: List<LongRange>, fromMs: Long, toMs: Long) {
        this.series = series
        this.charging = charging
        this.fromMs = fromMs
        this.toMs = maxOf(toMs, fromMs + 1)
        rebuild()
        invalidate()
    }

    /** Deckt die Kurve einmal von links auf; ohne Animationen sofort vollständig. */
    fun reveal(delayMs: Long = 0) {
        if (!NovaMotion.enabled(context)) {
            shown = 1f
            invalidate()
            return
        }
        shown = 0f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900
            startDelay = delayMs
            interpolator = NovaMotion.EASE_OUT
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    private fun pad() = 4 * density

    private fun x(t: Long): Float = pad() + (width - 2 * pad()) * ((t - fromMs).toFloat() / (toMs - fromMs))

    private fun y(percent: Double): Float {
        val usable = height - 2 * pad() - 10 * density // unten Platz für den Ladestrich
        return pad() + usable * (1f - (percent.coerceIn(0.0, 100.0) / 100.0).toFloat())
    }

    private fun rebuild() {
        if (width == 0 || height == 0) return
        paths = series.map { s ->
            val path = android.graphics.Path()
            var drawing = false
            var lastValue: Double? = null
            for ((t, v) in s.points) {
                if (v == null) {
                    drawing = false
                    lastValue = null
                    continue
                }
                val px = x(t.coerceIn(fromMs, toMs))
                if (drawing) path.lineTo(px, y(v)) else path.moveTo(px, y(v))
                drawing = true
                lastValue = v
            }
            // Letzten Stand bis "jetzt" weiterführen: unverändert heißt, der Wert gilt noch.
            lastValue?.let { path.lineTo(x(toMs), y(it)) }
            path to Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s.strokeDp * density
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = s.color
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        for (p in listOf(0.0, 50.0, 100.0)) canvas.drawLine(pad(), y(p), width - pad(), y(p), grid)
        val clipRight = pad() + (width - 2 * pad()) * shown
        canvas.save()
        canvas.clipRect(0f, 0f, clipRight + pad(), height.toFloat())
        val bottom = height - pad() - 2 * density
        for (range in charging) {
            canvas.drawLine(x(range.first.coerceIn(fromMs, toMs)), bottom, x(range.last.coerceIn(fromMs, toMs)), bottom, chargePaint)
        }
        for ((path, paint) in paths) canvas.drawPath(path, paint)
        canvas.restore()
    }
}

/**
 * Das NØVA-Zeichen Ø als Linie: erst läuft der Ring, dann schneidet der Strich hindurch.
 * [progress] 0..1 steuert beides; ohne Animation wird es fertig gezeichnet.
 */
class NovaLogoView(context: Context, private val strokeFraction: Float = 0.06f) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = NovaUi.INK
    }
    private val bounds = RectF()

    var progress: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val stroke = size * strokeFraction
        paint.strokeWidth = stroke
        val cx = width / 2f
        val cy = height / 2f
        val r = size / 2f - stroke * 1.5f
        bounds.set(cx - r, cy - r, cx + r, cy + r)

        val ring = (progress / RING_END).coerceIn(0f, 1f)
        if (ring > 0f) canvas.drawArc(bounds, -90f, 360f * ring, false, paint)

        val slash = ((progress - SLASH_START) / (1f - SLASH_START)).coerceIn(0f, 1f)
        if (slash > 0f) {
            // Diagonale von unten links nach oben rechts, ragt leicht über den Ring hinaus.
            val reach = r * 1.18f
            val d = (reach / Math.sqrt(2.0)).toFloat()
            val x0 = cx - d
            val y0 = cy + d
            canvas.drawLine(x0, y0, x0 + 2 * d * slash, y0 - 2 * d * slash, paint)
        }
    }

    private companion object {
        const val RING_END = 0.7f
        const val SLASH_START = 0.62f
    }
}
