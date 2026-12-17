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
