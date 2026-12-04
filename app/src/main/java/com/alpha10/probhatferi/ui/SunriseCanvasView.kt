package com.alpha10.probhatferi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.min

/**
 * Serene, minimal dawn sunrise view: smoothly animates a warm morning sun
 * rising above the horizon with soft gradients that fade completely to transparent
 * well inside view bounds so top, sides, and bottom blend seamlessly into the background.
 */
class SunriseCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var riseProgress = 0f
    private var glowPulse = 0f
    private var riseAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    private val skyWashPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val horizonLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun startSunrise(durationMs: Long = 2600L) {
        riseAnimator?.cancel()
        riseProgress = 0f
        riseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.35f)
            addUpdateListener { anim ->
                riseProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }

        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2400L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                glowPulse = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stopAnimations() {
        riseAnimator?.cancel()
        pulseAnimator?.cancel()
    }

    override fun onDetachedFromWindow() {
        stopAnimations()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val horizonY = h * 0.72f
        val bottomSpace = (h - horizonY - 4f).coerceAtLeast(16f)
        val sunRadius = min(w * 0.14f, horizonY * 0.25f)

        // Rise smoothly from behind the horizon line without ever clipping top edges
        val startCy = horizonY + sunRadius * 0.75f
        val endCy = horizonY - sunRadius * 1.00f
        val cy = startCy + (endCy - startCy) * riseProgress

        // Clip sun and upper aura strictly above horizon line
        val upperSave = canvas.save()
        canvas.clipRect(0f, 0f, w, horizonY)

        // Subtle morning sky warmth: clamped strictly so it hits 0 alpha before view edges
        val maxSkyRadius = minOf(cx * 0.92f, horizonY * 0.94f)
        skyWashPaint.shader = RadialGradient(
            cx,
            horizonY,
            maxSkyRadius,
            intArrayOf(
                Color.argb((65 * riseProgress).toInt(), 254, 215, 170),
                Color.argb((22 * riseProgress).toInt(), 253, 230, 138),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, horizonY, maxSkyRadius, skyWashPaint)

        // Outer soft dawn aura: bounded so (cy - auraRadius) stays >= 4px inside view top
        val maxTopRoom = (cy - 4f).coerceAtLeast(sunRadius * 1.4f)
        val auraRadius = minOf(sunRadius * (2.20f + 0.16f * glowPulse), maxTopRoom, cx * 0.92f)
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            auraRadius,
            intArrayOf(
                Color.argb((125 * (0.35f + 0.65f * riseProgress)).toInt(), 255, 204, 77),
                Color.argb((52 * riseProgress).toInt(), 249, 115, 22),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // Inner solar halo
        val innerHaloRadius = min(sunRadius * (1.38f + 0.06f * glowPulse), auraRadius * 0.85f)
        innerHaloPaint.shader = RadialGradient(
            cx,
            cy,
            innerHaloRadius,
            intArrayOf(
                Color.argb((105 * riseProgress).toInt(), 255, 235, 153),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.32f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, innerHaloRadius, innerHaloPaint)

        // Warm morning sun disc
        sunPaint.shader = LinearGradient(
            cx,
            cy - sunRadius,
            cx,
            cy + sunRadius,
            Color.parseColor("#FFE082"),
            Color.parseColor("#F97316"),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, sunRadius, sunPaint)

        canvas.restoreToCount(upperSave)

        // Soft fading horizon line (fades smoothly to transparent at both ends)
        val horizonWidth = min(w * 0.66f, sunRadius * 5.2f)
        val leftX = cx - horizonWidth / 2f
        val rightX = cx + horizonWidth / 2f
        horizonLinePaint.shader = LinearGradient(
            leftX,
            horizonY,
            rightX,
            horizonY,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb((175 * (0.35f + 0.65f * riseProgress)).toInt(), 245, 158, 11),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(leftX, horizonY, rightX, horizonY, horizonLinePaint)

        // Lower horizon mist reflection: draw radial circle clipped below horizonY with radius <= bottomSpace
        // so it reaches 100% transparent smoothly BEFORE reaching bottom or side edges.
        val lowerSave = canvas.save()
        canvas.clipRect(0f, horizonY, w, h)
        val mistRadius = minOf(bottomSpace * 0.92f, horizonWidth * 0.45f)
        mistPaint.shader = RadialGradient(
            cx,
            horizonY,
            mistRadius,
            intArrayOf(
                Color.argb((58 * riseProgress).toInt(), 251, 146, 60),
                Color.argb((18 * riseProgress).toInt(), 253, 224, 71),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, horizonY, mistRadius, mistPaint)
        canvas.restoreToCount(lowerSave)
    }
}
