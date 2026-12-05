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
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Large, sleek capsule loading bar matching PROBHAT FERI's blue app palette:
 * crisp rounded border stroke with a full-capsule fluid fill inside.
 */
class DawnProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var animatedProgress = 0f
    private var targetProgress = 0
    private var progressAnimator: ValueAnimator? = null

    private val strokePx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        2.5f,
        resources.displayMetrics
    )

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A73E8")
        style = Paint.Style.STROKE
        strokeWidth = strokePx
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerRect = RectF()
    private val innerClipRect = RectF()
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
            duration = 420L
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener { anim ->
                animatedProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /**
     * Updates the capsule fill directly at 60fps from a time-synchronized driver
     * without cancelling active animations, guaranteeing monotonic progress.
     */
    fun setSmoothProgress(value: Float) {
        val clamped = value.coerceIn(0f, 100f)
        if (clamped < animatedProgress) return
        progressAnimator?.cancel()
        progressAnimator = null
        animatedProgress = clamped
        targetProgress = clamped.toInt()
        invalidate()
    }

    fun animateToComplete(durationMs: Long = 240L, onCompleted: () -> Unit) {
        progressAnimator?.cancel()
        val startVal = animatedProgress.coerceIn(0f, 100f)
        if (startVal >= 100f) {
            animatedProgress = 100f
            targetProgress = 100
            invalidate()
            onCompleted()
            return
        }
        targetProgress = 100
        progressAnimator = ValueAnimator.ofFloat(startVal, 100f).apply {
            duration = durationMs.coerceAtLeast(80L)
            interpolator = DecelerateInterpolator(1.4f)
            var notified = false
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                animatedProgress = v
                invalidate()
                if (!notified && v >= 99.9f) {
                    notified = true
                    animatedProgress = 100f
                    onCompleted()
                }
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

        val halfStroke = strokePx / 2f
        outerRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
        val outerCorner = outerRect.height() / 2f

        // Clean capsule track background
        canvas.drawRoundRect(outerRect, outerCorner, outerCorner, trackPaint)

        // Inner capsule fill area slightly inset inside border stroke
        val inset = strokePx * 0.45f
        innerClipRect.set(
            outerRect.left + inset,
            outerRect.top + inset,
            outerRect.right - inset,
            outerRect.bottom - inset
        )
        val innerCorner = innerClipRect.height() / 2f

        val fraction = (animatedProgress / 100f).coerceIn(0f, 1f)
        if (fraction > 0.005f) {
            val minWidth = innerClipRect.height()
            val fillRight = (innerClipRect.left + innerClipRect.width() * fraction)
                .coerceAtLeast(minWidth.coerceAtMost(innerClipRect.right))

            fillRect.set(innerClipRect.left, innerClipRect.top, fillRight, innerClipRect.bottom)
            fillPaint.shader = LinearGradient(
                innerClipRect.left,
                innerClipRect.centerY(),
                innerClipRect.right,
                innerClipRect.centerY(),
                intArrayOf(
                    Color.parseColor("#1A73E8"),
                    Color.parseColor("#0A8AA8")
                ),
                null,
                Shader.TileMode.CLAMP
            )

            val save = canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(innerClipRect, innerCorner, innerCorner, Path.Direction.CW)
            canvas.clipPath(clipPath)
            canvas.drawRoundRect(fillRect, innerCorner, innerCorner, fillPaint)
            canvas.restoreToCount(save)
        }

        // Crisp app-blue outer capsule outline on top
        canvas.drawRoundRect(outerRect, outerCorner, outerCorner, borderPaint)
    }
}
