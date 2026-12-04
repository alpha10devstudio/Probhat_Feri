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
 * Minimal dawn sunrise view: smoothly animates a warm morning sun rising above
 * a soft curved horizon with natural radial glow.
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

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val horizonLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }
    private val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun startSunrise(durationMs: Long = 1350L) {
        riseAnimator?.cancel()
        riseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener { anim ->
                riseProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }

        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1800L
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
        val horizonY = h * 0.80f
        val sunRadius = min(w, h) * 0.25f

        // Rise smoothly from tucked below horizon up into clean morning elevation
        val startCy = horizonY + sunRadius * 0.65f
        val endCy = horizonY - sunRadius * 0.92f
        val cy = startCy + (endCy - startCy) * riseProgress

        // Clip sun above the horizon line so it emerges naturally from the horizon
        val saveCount = canvas.save()
        canvas.clipRect(0f, 0f, w, horizonY)

        // Outer soft dawn aura
        val auraRadius = sunRadius * (2.25f + 0.18f * glowPulse)
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            auraRadius,
            intArrayOf(
                Color.argb((120 * (0.4f + 0.6f * riseProgress)).toInt(), 255, 193, 7),
                Color.argb((55 * riseProgress).toInt(), 251, 146, 60),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // Warm morning sun disc
        sunPaint.shader = LinearGradient(
            cx,
            cy - sunRadius,
            cx,
            cy + sunRadius,
            Color.parseColor("#FFD54F"),
            Color.parseColor("#F97316"),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, sunRadius, sunPaint)

        canvas.restoreToCount(saveCount)

        // Soft fading mist line right on the horizon
        val horizonWidth = w * 0.72f
        val leftX = cx - horizonWidth / 2f
        val rightX = cx + horizonWidth / 2f
        horizonLinePaint.shader = LinearGradient(
            leftX,
            horizonY,
            rightX,
            horizonY,
            intArrayOf(
                Color.TRANSPARENT,
                Color.parseColor("#F59E0B"),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawLine(leftX, horizonY, rightX, horizonY, horizonLinePaint)

        // Soft warm reflection below horizon
        mistPaint.shader = RadialGradient(
            cx,
            horizonY + 2f,
            horizonWidth * 0.38f,
            intArrayOf(
                Color.argb((45 * riseProgress).toInt(), 245, 158, 11),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(leftX, horizonY, rightX, h, mistPaint)
    }
}
