package com.alpha10.probhatferi.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight animated Canvas waveform equalizer driven by SpeechRecognizer RMS levels
 * while voice listening is active. Stops cleanly when listening ends or view detaches.
 */
class VoiceWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barCount = 9
    private val barHeights = FloatArray(barCount) { 0.18f }
    private var targetLevel = 0.16f
    private var smoothedLevel = 0.16f
    private var phase = 0f
    private var isListeningActive = false

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A73E8")
        style = Paint.Style.FILL
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isListeningActive) return
            phase += 0.24f
            if (phase > (2f * PI).toFloat()) {
                phase -= (2f * PI).toFloat()
            }
            smoothedLevel += (targetLevel - smoothedLevel) * 0.30f
            // Decay gently toward quiet breathing floor so animation reacts cleanly between words
            targetLevel = (targetLevel * 0.90f).coerceAtLeast(0.16f)

            for (i in 0 until barCount) {
                val centerWeight = 1f - (kotlin.math.abs(i - (barCount - 1) / 2f) / (barCount * 0.65f))
                val wave = 0.5f + 0.5f * sin(phase + i * 0.72f)
                val targetBar = (0.14f + smoothedLevel * centerWeight * (0.45f + 0.55f * wave))
                    .coerceIn(0.14f, 1.0f)
                barHeights[i] += (targetBar - barHeights[i]) * 0.45f
            }

            invalidate()
            postDelayed(this, 32L)
        }
    }

    fun setBarColor(color: Int) {
        if (barPaint.color != color) {
            barPaint.color = color
            invalidate()
        }
    }

    fun setListening(active: Boolean) {
        if (isListeningActive == active) return
        isListeningActive = active
        removeCallbacks(frameRunnable)
        if (active) {
            targetLevel = 0.24f
            smoothedLevel = 0.20f
            post(frameRunnable)
        } else {
            targetLevel = 0f
            smoothedLevel = 0f
            for (i in barHeights.indices) {
                barHeights[i] = 0.14f
            }
            invalidate()
        }
    }

    fun updateRmsDb(rmsdB: Float) {
        if (!isListeningActive) return
        // SpeechRecognizer rmsdB typically falls in [-2.0, 10.0]
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.14f, 1.0f)
        if (normalized > targetLevel) {
            targetLevel = normalized
        } else {
            targetLevel = (targetLevel * 0.7f) + (normalized * 0.3f)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameRunnable)
        isListeningActive = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val barWidth = dpToPx(2.5f).coerceAtMost(w / (barCount * 2f))
        val gap = if (barCount > 1) ((w - barCount * barWidth) / (barCount - 1)).coerceAtLeast(dpToPx(2f)) else 0f
        val totalUsed = barCount * barWidth + (barCount - 1) * gap
        val startX = ((w - totalUsed) / 2f).coerceAtLeast(0f)
        val maxBarH = (h - dpToPx(4f)).coerceAtLeast(dpToPx(6f))
        val corner = barWidth / 2f
        val centerY = h / 2f

        for (i in 0 until barCount) {
            val bh = (maxBarH * barHeights[i]).coerceAtLeast(barWidth)
            val left = startX + i * (barWidth + gap)
            val top = centerY - bh / 2f
            val bottom = centerY + bh / 2f
            canvas.drawRoundRect(left, top, left + barWidth, bottom, corner, corner, barPaint)
        }
    }

    private fun dpToPx(dp: Float): Float {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
    }
}
