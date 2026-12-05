package com.alpha10.probhatferi.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.data.KeyboardLanguage
import com.alpha10.probhatferi.databinding.ActivitySplashBinding
import com.alpha10.probhatferi.keyboard.FontManager
import com.alpha10.probhatferi.keyboard.KeyFeedbackController
import com.alpha10.probhatferi.keyboard.KeyFontRole
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Minimal dawn sunrise loading screen:
 *  - Plays a slow, natural seamless sunrise animation
 *  - Reveals "প্রভাতফেরী" with a smooth typewriter + blinking cursor effect using nb_bold_splash.ttf
 *  - Synchronizes DawnProgressView with total display duration + real initialization steps
 *    so 100% completes smoothly a couple hundred milliseconds before transitioning to MainActivity.
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val mainHandler = Handler(Looper.getMainLooper())

    private var initFinished = false
    private var initFraction = 0.0f
    private var syncTimelineReachedEnd = false
    private var completionStarted = false
    private var hasNavigatedHome = false
    private var baseBrandingBottomPadPx = 0

    private var progressSyncAnimator: ValueAnimator? = null
    private var typewriterStepIndex = 0
    private var cursorVisible = true
    private var typewriterFinished = false

    private val fullTitle = "প্রভাতফেরী"
    // Clean UTF-16 cluster boundaries so no partial virama ("্") ever renders mid-type
    private val clusterEndIndices = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10)
    private val stepDelaysMs = longArrayOf(220L, 185L, 175L, 190L, 175L, 185L, 175L, 190L)

    private val typewriterRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || hasNavigatedHome) return
            if (typewriterStepIndex < clusterEndIndices.size) {
                typewriterStepIndex++
                cursorVisible = true
                renderTypewriterTitle()
                if (typewriterStepIndex < clusterEndIndices.size) {
                    mainHandler.postDelayed(this, stepDelaysMs[typewriterStepIndex])
                } else {
                    typewriterFinished = true
                    mainHandler.postDelayed(cursorBlinkRunnable, 340L)
                }
            }
        }
    }

    private val cursorBlinkRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed || hasNavigatedHome || completionStarted) return
            cursorVisible = !cursorVisible
            renderTypewriterTitle()
            mainHandler.postDelayed(this, 360L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        baseBrandingBottomPadPx = binding.splashBottomBranding.paddingBottom
        applySafeAreaInsets()
        hideNavigationBarForSplash()

        runCatching { ResourcesCompat.getFont(this, R.font.nb_bold_splash) }
            .getOrNull()
            ?.let { binding.tvSplashAppName.typeface = it }

        startTypewriterEffect()
        binding.sunriseView.startSunrise(SUNRISE_ANIMATION_DURATION_MS)
        startSynchronizedProgressDriver()
        runRealInitialization()
    }

    private fun startTypewriterEffect() {
        typewriterStepIndex = 0
        typewriterFinished = false
        cursorVisible = true
        binding.tvSplashAppName.alpha = 1f
        binding.tvSplashAppName.translationY = 0f
        renderTypewriterTitle()
        mainHandler.postDelayed(typewriterRunnable, stepDelaysMs[0])
    }

    private fun renderTypewriterTitle(hideCursorCompletely: Boolean = false) {
        val revealedLen = if (typewriterStepIndex == 0) {
            0
        } else {
            clusterEndIndices[(typewriterStepIndex - 1).coerceAtMost(clusterEndIndices.lastIndex)]
        }
        val visibleText = fullTitle.substring(0, revealedLen)
        val cursorColor = if (hideCursorCompletely || !cursorVisible) {
            Color.TRANSPARENT
        } else {
            Color.parseColor("#1A73E8")
        }
        val ssb = SpannableStringBuilder(visibleText)
        val cursorStart = ssb.length
        ssb.append("|")
        ssb.setSpan(
            object : MetricAffectingSpan() {
                override fun updateMeasureState(tp: TextPaint) {
                    tp.typeface = Typeface.SANS_SERIF
                }
                override fun updateDrawState(tp: TextPaint) {
                    tp.typeface = Typeface.SANS_SERIF
                }
            },
            cursorStart,
            ssb.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        ssb.setSpan(
            ForegroundColorSpan(cursorColor),
            cursorStart,
            ssb.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        binding.tvSplashAppName.text = ssb
    }

    private fun startSynchronizedProgressDriver() {
        progressSyncAnimator?.cancel()
        binding.pbSplashInit.setSmoothProgress(0f)
        progressSyncAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = PROGRESS_SYNC_DURATION_MS
            interpolator = DecelerateInterpolator(1.05f)
            addUpdateListener { anim ->
                if (completionStarted) return@addUpdateListener
                val timeFraction = anim.animatedValue as Float
                val maxCap = if (initFinished) 94f else (18f + initFraction * 68f).coerceAtMost(86f)
                val targetPct = (timeFraction * 94f).coerceAtMost(maxCap)
                binding.pbSplashInit.setSmoothProgress(targetPct)
                if (timeFraction >= 0.999f) {
                    syncTimelineReachedEnd = true
                    maybeFinishSplashWithFullProgress()
                }
            }
            start()
        }
    }

    private fun applySafeAreaInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.splashRoot) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.splashBottomBranding.setPadding(
                binding.splashBottomBranding.paddingLeft,
                binding.splashBottomBranding.paddingTop,
                binding.splashBottomBranding.paddingRight,
                baseBrandingBottomPadPx + sysBars.bottom
            )
            insets
        }
    }

    private fun hideNavigationBarForSplash() {
        val controller = WindowInsetsControllerCompat(window, binding.splashRoot)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    private fun runRealInitialization() {
        lifecycleScope.launch {
            initFraction = 0.08f

            // Step 1: Initialize Settings DataStore & migrate/seed defaults
            val settingsRepo = SettingsRepository(applicationContext)
            withContext(Dispatchers.IO) {
                settingsRepo.ensureDefaultThemesSeeded()
            }
            val currentSettings = settingsRepo.settingsFlow.first()
            initFraction = 0.40f

            // Step 2: Preload Bengali, English & Symbol typefaces cleanly
            val fontManager = FontManager(applicationContext)
            withContext(Dispatchers.IO) {
                fontManager.resolveTypeface("ক", KeyFontRole.BENGALI, 500)
                fontManager.resolveTypeface("A", KeyFontRole.ENGLISH, 500)
                fontManager.resolveTypeface("৳", KeyFontRole.UNICODE_SYMBOL, 500)
            }
            initFraction = 0.72f

            // Step 3: Warm up clipboard history (pruning expired unpinned items), suggestions & audio
            withContext(Dispatchers.IO) {
                ClipboardRepository(applicationContext)
                    .pruneExpiredNow(currentSettings.clipboardAutoDeleteHours)
                WordSuggestionEngine.suggest("বাং", KeyboardLanguage.BENGALI, 3)
                KeyFeedbackController(applicationContext).release()
            }
            initFraction = 1.0f
            initFinished = true
            maybeFinishSplashWithFullProgress()
        }
    }

    private fun maybeFinishSplashWithFullProgress() {
        if (hasNavigatedHome || completionStarted || !initFinished || !syncTimelineReachedEnd) return
        completionStarted = true
        mainHandler.removeCallbacks(cursorBlinkRunnable)
        if (!typewriterFinished) {
            mainHandler.removeCallbacks(typewriterRunnable)
            typewriterStepIndex = clusterEndIndices.size
            typewriterFinished = true
        }
        renderTypewriterTitle(hideCursorCompletely = true)

        binding.pbSplashInit.animateToComplete(FINAL_FILL_DURATION_MS) {
            mainHandler.postDelayed({ navigateToHome() }, POST_COMPLETE_HOLD_MS)
        }
    }

    private fun navigateToHome() {
        if (hasNavigatedHome || isFinishing || isDestroyed) return
        hasNavigatedHome = true

        mainHandler.removeCallbacksAndMessages(null)
        progressSyncAnimator?.cancel()
        binding.sunriseView.stopAnimations()

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        finish()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        progressSyncAnimator?.cancel()
        binding.sunriseView.stopAnimations()
        super.onDestroy()
    }

    companion object {
        private const val SUNRISE_ANIMATION_DURATION_MS = 2600L
        private const val PROGRESS_SYNC_DURATION_MS = 2780L
        private const val FINAL_FILL_DURATION_MS = 240L
        private const val POST_COMPLETE_HOLD_MS = 200L
    }
}
