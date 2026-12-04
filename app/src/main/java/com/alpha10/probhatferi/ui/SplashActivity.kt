package com.alpha10.probhatferi.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Minimal dawn sunrise loading screen:
 *  - Plays a slow, natural seamless sunrise animation
 *  - Displays "প্রভাতফেরী" rendered with nb_bold_splash.ttf
 *  - Synchronizes DawnProgressView with real application initialization steps
 *  - Transitions smoothly into MainActivity once both initialization and
 *    the sunrise display duration have completed
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val mainHandler = Handler(Looper.getMainLooper())

    private var initFinished = false
    private var minSunriseElapsed = false
    private var hasNavigatedHome = false
    private var baseBrandingBottomPadPx = 0

    private val sunriseTimerRunnable = Runnable {
        minSunriseElapsed = true
        maybeNavigateHome()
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

        binding.tvSplashAppName.alpha = 0f
        binding.tvSplashAppName.translationY = resources.displayMetrics.density * 10f
        binding.tvSplashAppName.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(220L)
            .setDuration(1100L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()

        binding.sunriseView.startSunrise(SUNRISE_ANIMATION_DURATION_MS)
        mainHandler.postDelayed(sunriseTimerRunnable, MIN_DISPLAY_DURATION_MS)

        runRealInitialization()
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
            binding.pbSplashInit.setProgress(8, animate = false)

            // Step 1: Initialize Settings DataStore & seed default "3D Keys" theme
            val settingsRepo = SettingsRepository(applicationContext)
            withContext(Dispatchers.IO) {
                settingsRepo.ensureDefaultThemesSeeded()
            }
            settingsRepo.settingsFlow.first()
            binding.pbSplashInit.setProgress(35, animate = true)

            // Step 2: Preload Bengali, English & Symbol typefaces cleanly
            val fontManager = FontManager(applicationContext)
            withContext(Dispatchers.IO) {
                fontManager.resolveTypeface("ক", KeyFontRole.BENGALI, 500)
                fontManager.resolveTypeface("A", KeyFontRole.ENGLISH, 500)
                fontManager.resolveTypeface("৳", KeyFontRole.UNICODE_SYMBOL, 500)
            }
            binding.pbSplashInit.setProgress(68, animate = true)

            // Step 3: Warm up clipboard history, word suggestion lexicon & audio assets
            withContext(Dispatchers.IO) {
                ClipboardRepository(applicationContext)
                WordSuggestionEngine.suggest("বাং", KeyboardLanguage.BENGALI, 3)
                KeyFeedbackController(applicationContext).release()
            }
            binding.pbSplashInit.setProgress(100, animate = true)

            // Allow final 100% fill animation to visually settle cleanly
            delay(280L)
            initFinished = true
            maybeNavigateHome()
        }
    }

    private fun maybeNavigateHome() {
        if (hasNavigatedHome || !initFinished || !minSunriseElapsed) return
        navigateToHome()
    }

    private fun navigateToHome() {
        if (hasNavigatedHome) return
        hasNavigatedHome = true

        mainHandler.removeCallbacks(sunriseTimerRunnable)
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
        binding.sunriseView.stopAnimations()
        super.onDestroy()
    }

    companion object {
        private const val SUNRISE_ANIMATION_DURATION_MS = 2600L
        private const val MIN_DISPLAY_DURATION_MS = 3000L
    }
}
