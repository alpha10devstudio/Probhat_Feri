package com.alpha10.probhatferi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Sleek, minimal rounded-pill dawn progress indicator.
 * Renders a soft track and fluid Golden Yellow -> Warm Orange -> Deep Blue
 * progress fill animated smoothly in sync with real initialization steps.
 */
class DawnProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var animatedProgress = 0f
    private var targetProgress = 0
    private var progressAnimator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6ECF4")
        style = Paint.Style.FILL
    }
    private val trackBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D5E0EE")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tipGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val trackRect = RectF()
    private val fillRect = RectF()
    private val clipPath = Path()

    var progress: Int
        get() = targetProgress
        set(value) {
            setProgress(value, animate = true)
        }

    fun setProgress(value: Int, animate: Boolean = true) {
        val clamped = value.coerceIn(0, 100)
        if (clamped < targetProgress) return
        targetProgress = clamped

        progressAnimator?.cancel()
        if (!animate) {
            animatedProgress = clamped.toFloat()
            invalidate()
            return
        }

        val startVal = animatedProgress
        val endVal = clamped.toFloat()
        if (endVal <= startVal) return

        progressAnimator = ValueAnimator.ofFloat(startVal, endVal).apply {
            duration = 380L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                animatedProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        progressAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = 1f
        trackRect.set(pad, pad, w - pad, h - pad)
        val corner = trackRect.height() / 2f

        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)
        canvas.drawRoundRect(trackRect, corner, corner, trackBorderPaint)

        val fraction = (animatedProgress / 100f).coerceIn(0f, 1f)
        if (fraction <= 0.005f) return

        val minVisibleWidth = trackRect.height()
        val fillRight = (trackRect.left + trackRect.width() * fraction)
            .coerceAtLeast((trackRect.left + minVisibleWidth).coerceAtMost(trackRect.right))

        fillRect.set(trackRect.left, trackRect.top, fillRight, trackRect.bottom)

        fillPaint.shader = LinearGradient(
            trackRect.left,
            trackRect.centerY(),
            trackRect.right,
            trackRect.centerY(),
            intArrayOf(
                Color.parseColor("#FFD54F"),
                Color.parseColor("#F97316"),
                Color.parseColor("#1D4ED8")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        val save = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(trackRect, corner, corner, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.drawRoundRect(fillRect, corner, corner, fillPaint)

        // Subtle warm highlight near leading edge
        tipGlowPaint.color = Color.argb(75, 255, 255, 255)
        val highlightX = (fillRect.right - corner * 0.9f).coerceAtLeast(trackRect.left + corner)
        canvas.drawCircle(highlightX, trackRect.centerY(), corner * 0.45f, tipGlowPaint)
        canvas.restoreToCount(save)
    }
}
