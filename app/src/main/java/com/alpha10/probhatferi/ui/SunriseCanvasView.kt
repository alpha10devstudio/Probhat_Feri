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
 * Serene, minimal dawn sunrise view: smoothly and slowly animates a warm
 * morning sun rising from beneath the horizon with layered radial aura
 * and golden mist reflection.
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
        strokeWidth = 3f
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
        val horizonY = h * 0.78f
        val sunRadius = min(w, h) * 0.24f

        // Rise gracefully from tucked beneath the horizon up to serene morning height
        val startCy = horizonY + sunRadius * 0.78f
        val endCy = horizonY - sunRadius * 1.02f
        val cy = startCy + (endCy - startCy) * riseProgress

        val saveCount = canvas.save()
        canvas.clipRect(0f, 0f, w, horizonY)

        // Subtle morning sky warmth expanding with sunrise progress
        val skyRadius = w * 0.56f
        skyWashPaint.shader = RadialGradient(
            cx,
            horizonY,
            skyRadius,
            intArrayOf(
                Color.argb((72 * riseProgress).toInt(), 254, 215, 170),
                Color.argb((26 * riseProgress).toInt(), 253, 230, 138),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, horizonY, skyRadius, skyWashPaint)

        // Outer soft golden-orange dawn aura
        val auraRadius = sunRadius * (2.5f + 0.22f * glowPulse)
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            auraRadius,
            intArrayOf(
                Color.argb((130 * (0.35f + 0.65f * riseProgress)).toInt(), 255, 204, 77),
                Color.argb((65 * riseProgress).toInt(), 249, 115, 22),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // Inner crisp solar halo
        val innerHaloRadius = sunRadius * (1.42f + 0.08f * glowPulse)
        innerHaloPaint.shader = RadialGradient(
            cx,
            cy,
            innerHaloRadius,
            intArrayOf(
                Color.argb((110 * riseProgress).toInt(), 255, 235, 153),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.35f, 1f),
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

        canvas.restoreToCount(saveCount)

        // Soft warm mist horizon line
        val horizonWidth = w * 0.76f
        val leftX = cx - horizonWidth / 2f
        val rightX = cx + horizonWidth / 2f
        horizonLinePaint.shader = LinearGradient(
            leftX,
            horizonY,
            rightX,
            horizonY,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb((195 * (0.35f + 0.65f * riseProgress)).toInt(), 245, 158, 11),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(leftX, horizonY, rightX, horizonY, horizonLinePaint)

        // Subtle shimmer reflection below horizon
        mistPaint.shader = RadialGradient(
            cx,
            horizonY + 2f,
            horizonWidth * 0.42f,
            intArrayOf(
                Color.argb((52 * riseProgress).toInt(), 251, 146, 60),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(leftX, horizonY, rightX, h, mistPaint)
    }
}
