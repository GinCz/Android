package com.gincz.ginlauncher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Living Ethereal Dark Wave Strands Screensaver.
 * Renders barely-visible, living, undulating wave contours (purple, green, cyan)
 * on a pure OLED pitch-black background.
 * Ultra-subtle, deep, dark, and organic.
 */
class AmbientWavesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var phase = 0f
    private var animator: ValueAnimator? = null
    private var isAnimating = false

    // 4 Ethereal living wave strand paints (subtle translucent strokes)
    private val strandPaintViolet = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val strandPaintEmerald = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
    }
    private val strandPaintCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        strokeCap = Paint.Cap.ROUND
    }
    private val strandPaintIndigo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
    }

    // Secondary sheer aura stroke for organic breathing depth
    private val glowPaintViolet = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7.0f
    }
    private val glowPaintEmerald = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6.0f
    }

    private val pathStrand1 = Path()
    private val pathStrand2 = Path()
    private val pathStrand3 = Path()
    private val pathStrand4 = Path()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun start() {
        if (isAnimating) return
        isAnimating = true
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
            duration = 24_000L // 24 seconds per harmonic cycle for majestic slow movement
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animation ->
                phase = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stop() {
        isAnimating = false
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stop()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 10f || h <= 10f) return

        // 1. Pure 100% OLED pitch-black background
        canvas.drawColor(Color.BLACK)

        val p = phase
        val steps = 36
        val dx = w / steps

        // =====================================================================
        // STRAND 1: Ethereal Violet / Orchid undulating edge (barely visible)
        // =====================================================================
        pathStrand1.reset()
        val baseY1 = h * 0.44f
        val amp1 = h * 0.11f
        val freq1 = (2 * PI / w).toFloat() * 1.05f

        var startY1 = baseY1 + amp1 * sin(freq1 * 0f + p)
        pathStrand1.moveTo(0f, startY1)

        for (i in 1..steps) {
            val cx = i * dx
            val cy = baseY1 +
                    amp1 * sin(freq1 * cx + p) +
                    (h * 0.035f * sin(freq1 * 0.45f * cx - p * 0.7f)) +
                    (h * 0.02f * cos(freq1 * 1.8f * cx + p * 1.2f))
            pathStrand1.lineTo(cx, cy)
        }

        // Soft subtle glow halo
        glowPaintViolet.shader = LinearGradient(
            0f, baseY1, w, baseY1,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(16, 168, 85, 247),  // #A855F7, ultra faint ~6%
                Color.argb(22, 192, 132, 252), // #C084FC, ~8%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.4f, 0.75f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand1, glowPaintViolet)

        // Core thin edge strand
        strandPaintViolet.shader = LinearGradient(
            0f, baseY1, w, baseY1,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(38, 147, 51, 234),  // #9333EA, ~15%
                Color.argb(46, 192, 132, 252), // #C084FC, ~18%
                Color.argb(25, 126, 34, 206),  // #7E22CE, ~10%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.25f, 0.65f, 0.85f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand1, strandPaintViolet)

        // =====================================================================
        // STRAND 2: Ethereal Emerald / Aurora Mint undulating edge (faint green)
        // =====================================================================
        pathStrand2.reset()
        val baseY2 = h * 0.58f
        val amp2 = h * 0.13f
        val freq2 = (2 * PI / w).toFloat() * 1.25f
        val phase2 = -p * 0.85f + 1.9f

        var startY2 = baseY2 + amp2 * sin(freq2 * 0f + phase2)
        pathStrand2.moveTo(0f, startY2)

        for (i in 1..steps) {
            val cx = i * dx
            val cy = baseY2 +
                    amp2 * sin(freq2 * cx + phase2) +
                    (h * 0.04f * sin(freq2 * 0.5f * cx + p * 0.6f)) +
                    (h * 0.025f * cos(freq2 * 1.5f * cx - p * 0.9f))
            pathStrand2.lineTo(cx, cy)
        }

        // Soft subtle emerald glow
        glowPaintEmerald.shader = LinearGradient(
            0f, baseY2, w, baseY2,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(14, 16, 185, 129),  // #10B981, ~5%
                Color.argb(20, 52, 211, 153),  // #34D399, ~8%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.35f, 0.70f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand2, glowPaintEmerald)

        // Core thin emerald strand
        strandPaintEmerald.shader = LinearGradient(
            0f, baseY2, w, baseY2,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(32, 5, 150, 105),   // #059669, ~12%
                Color.argb(42, 52, 211, 153),  // #34D399, ~16%
                Color.argb(24, 16, 185, 129),  // #10B981, ~9%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.3f, 0.7f, 0.88f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand2, strandPaintEmerald)

        // =====================================================================
        // STRAND 3: Ethereal Deep Cyan / Teal wave contour
        // =====================================================================
        pathStrand3.reset()
        val baseY3 = h * 0.70f
        val amp3 = h * 0.09f
        val freq3 = (2 * PI / w).toFloat() * 0.85f
        val phase3 = p * 0.65f + 3.3f

        var startY3 = baseY3 + amp3 * sin(freq3 * 0f + phase3)
        pathStrand3.moveTo(0f, startY3)

        for (i in 1..steps) {
            val cx = i * dx
            val cy = baseY3 +
                    amp3 * sin(freq3 * cx + phase3) +
                    (h * 0.03f * cos(freq3 * 0.6f * cx + p * 0.5f))
            pathStrand3.lineTo(cx, cy)
        }

        strandPaintCyan.shader = LinearGradient(
            0f, baseY3, w, baseY3,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(26, 13, 148, 136),  // #0D9488, ~10%
                Color.argb(36, 45, 212, 191),  // #2DD4BF, ~14%
                Color.argb(20, 6, 182, 212),   // #06B6D4, ~8%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.2f, 0.6f, 0.85f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand3, strandPaintCyan)

        // =====================================================================
        // STRAND 4: Ethereal Indigo / Midnight Blue wave contour
        // =====================================================================
        pathStrand4.reset()
        val baseY4 = h * 0.32f
        val amp4 = h * 0.08f
        val freq4 = (2 * PI / w).toFloat() * 1.4f
        val phase4 = -p * 0.5f + 4.5f

        var startY4 = baseY4 + amp4 * sin(freq4 * 0f + phase4)
        pathStrand4.moveTo(0f, startY4)

        for (i in 1..steps) {
            val cx = i * dx
            val cy = baseY4 +
                    amp4 * sin(freq4 * cx + phase4) +
                    (h * 0.025f * sin(freq4 * 0.8f * cx + p * 0.7f))
            pathStrand4.lineTo(cx, cy)
        }

        strandPaintIndigo.shader = LinearGradient(
            0f, baseY4, w, baseY4,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(22, 99, 102, 241),  // #6366F1, ~8%
                Color.argb(32, 129, 140, 248), // #818CF8, ~12%
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(pathStrand4, strandPaintIndigo)
    }
}
