package com.alpha10.probhatferi.ui

import android.animation.ObjectAnimator
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.alpha10.probhatferi.R
import com.alpha10.probhatferi.clipboard.ClipboardRepository
import com.alpha10.probhatferi.databinding.ActivitySplashBinding
import com.alpha10.probhatferi.keyboard.FontManager
import com.alpha10.probhatferi.keyboard.KeyFontRole
import com.alpha10.probhatferi.keyboard.KeyFeedbackController
import com.alpha10.probhatferi.settings.SettingsRepository
import com.alpha10.probhatferi.typing.WordSuggestionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Two-stage loading screen:
 *  Stage 1: Minimal dawn sunrise + real application initialization progress + studio branding.
 *  Stage 2: Smooth crossfade into full-screen, center-cropped video playback with audio.
 *  Final: Smooth fade transition into MainActivity.
 */
class SplashActivity : AppCompatActivity(), TextureView.SurfaceTextureListener {

    private enum class Stage {
        STAGE_ONE,
        STAGE_TWO,
        DONE
    }

    private lateinit var binding: ActivitySplashBinding
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentStage: Stage = Stage.STAGE_ONE
    private var initFinished = false
    private var sunriseMinTimeElapsed = false
    private var videoSourceAvailable = false
    private var videoPrepared = false
    private var videoWidth = 0
    private var videoHeight = 0
    private var pausedPositionMs = 0
    private var hasNavigatedHome = false

    private var mediaPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var assetFd: AssetFileDescriptor? = null

    private var baseBrandingBottomPadPx = 0
    private var baseSkipTopMarginPx = 0
    private var baseSkipEndMarginPx = 0

    private val videoPrepareTimeoutRunnable = Runnable {
        if (currentStage == Stage.STAGE_ONE && !videoPrepared) {
            videoSourceAvailable = false
            maybeAdvanceFromStageOne()
        }
    }

    private val videoWatchdogRunnable = Runnable {
        if (currentStage == Stage.STAGE_TWO && !hasNavigatedHome) {
            navigateToHome()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        baseBrandingBottomPadPx = binding.splashBottomBranding.paddingBottom
        val skipLp = binding.btnSkipVideo.layoutParams as FrameLayout.LayoutParams
        baseSkipTopMarginPx = skipLp.topMargin
        baseSkipEndMarginPx = skipLp.marginEnd

        applySafeAreaInsets()
        hideSystemBarsForSplash()

        binding.videoTextureView.surfaceTextureListener = this
        binding.btnSkipVideo.setOnClickListener {
            navigateToHome()
        }

        // Start natural sunrise animation
        binding.sunriseView.startSunrise(1350L)
        mainHandler.postDelayed({
            sunriseMinTimeElapsed = true
            maybeAdvanceFromStageOne()
        }, 1400L)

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
            val lp = binding.btnSkipVideo.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = baseSkipTopMarginPx + sysBars.top
            lp.marginEnd = baseSkipEndMarginPx + sysBars.right
            binding.btnSkipVideo.layoutParams = lp
            insets
        }
    }

    private fun hideSystemBarsForSplash() {
        val controller = WindowInsetsControllerCompat(window, binding.splashRoot)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    private fun runRealInitialization() {
        lifecycleScope.launch {
            updateProgressSmoothly(12)

            // Step 1: Initialize Settings DataStore & seed default "3D Keys" theme on first launch
            val settingsRepo = SettingsRepository(applicationContext)
            withContext(Dispatchers.IO) {
                settingsRepo.ensureDefaultThemesSeeded()
            }
            settingsRepo.settingsFlow.first()
            updateProgressSmoothly(32)

            // Step 2: Preload custom Bengali, English & Symbol fonts so Stage 1 & IME render cleanly
            val fontManager = FontManager(applicationContext)
            val bnTypeface = withContext(Dispatchers.IO) {
                fontManager.resolveTypeface("প্রভাতফেরী", KeyFontRole.BENGALI, 700)
            }
            binding.tvSplashAppName.typeface = bnTypeface
            updateProgressSmoothly(60)

            // Step 3: Warm up clipboard store, word suggestions, and sound feedback assets
            withContext(Dispatchers.IO) {
                ClipboardRepository(applicationContext)
                WordSuggestionEngine.suggest("বাং", com.alpha10.probhatferi.data.KeyboardLanguage.BENGALI, 3)
                KeyFeedbackController(applicationContext).release()
            }
            updateProgressSmoothly(84)

            // Step 4: Prepare Stage 2 video asynchronously if present
            val preparedStarted = prepareStageTwoVideoIfAvailable()
            if (!preparedStarted) {
                videoSourceAvailable = false
                updateProgressSmoothly(100)
                initFinished = true
                delay(180L)
                maybeAdvanceFromStageOne()
            } else {
                videoSourceAvailable = true
                // Guard against slow prepare stalling Stage 1 forever
                mainHandler.postDelayed(videoPrepareTimeoutRunnable, 3200L)
            }
        }
    }

    private fun updateProgressSmoothly(target: Int) {
        val current = binding.pbSplashInit.progress
        val clamped = target.coerceIn(0, 100)
        if (clamped <= current) return
        ObjectAnimator.ofInt(binding.pbSplashInit, "progress", current, clamped).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            start()
        }
    }

    private fun prepareStageTwoVideoIfAvailable(): Boolean {
        // Primary: res/raw/splash_video.mp4 (uploaded by developer at app/src/main/res/raw/splash_video.mp4)
        val rawResId = resources.getIdentifier("splash_video", "raw", packageName)
        val rawUri = if (rawResId != 0) {
            Uri.parse("android.resource://$packageName/$rawResId")
        } else {
            null
        }

        // Secondary fallback: assets/loading/splash_video.mp4
        val afd = if (rawUri == null) {
            runCatching { assets.openFd("loading/splash_video.mp4") }.getOrNull()
        } else {
            null
        }

        if (rawUri == null && afd == null) {
            return false
        }

        return runCatching {
            releaseMediaPlayer()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                setVolume(1.0f, 1.0f)
                isLooping = false
                setOnVideoSizeChangedListener { _, w, h ->
                    this@SplashActivity.videoWidth = w
                    this@SplashActivity.videoHeight = h
                    applyCenterCropTransform()
                }
                setOnPreparedListener {
                    mainHandler.removeCallbacks(videoPrepareTimeoutRunnable)
                    videoPrepared = true
                    updateProgressSmoothly(100)
                    initFinished = true
                    applyCenterCropTransform()
                    maybeAdvanceFromStageOne()
                }
                setOnCompletionListener {
                    navigateToHome()
                }
                setOnErrorListener { _, _, _ ->
                    mainHandler.removeCallbacks(videoPrepareTimeoutRunnable)
                    videoSourceAvailable = false
                    videoPrepared = false
                    if (currentStage == Stage.STAGE_ONE) {
                        updateProgressSmoothly(100)
                        initFinished = true
                        maybeAdvanceFromStageOne()
                    } else {
                        navigateToHome()
                    }
                    true
                }
            }

            if (rawUri != null) {
                player.setDataSource(applicationContext, rawUri)
            } else if (afd != null) {
                assetFd = afd
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }

            if (binding.videoTextureView.isAvailable) {
                binding.videoTextureView.surfaceTexture?.let { st ->
                    videoSurface = Surface(st)
                    player.setSurface(videoSurface)
                }
            }

            mediaPlayer = player
            player.prepareAsync()
            true
        }.getOrElse {
            afd?.runCatching { close() }
            false
        }
    }

    private fun maybeAdvanceFromStageOne() {
        if (hasNavigatedHome || currentStage != Stage.STAGE_ONE) return
        if (!initFinished || !sunriseMinTimeElapsed) return

        if (videoSourceAvailable && videoPrepared && mediaPlayer != null) {
            transitionToStageTwo()
        } else {
            navigateToHome()
        }
    }

    private fun transitionToStageTwo() {
        if (currentStage != Stage.STAGE_ONE || hasNavigatedHome) return
        currentStage = Stage.STAGE_TWO

        // Hide all system bars cleanly for edge-to-edge full-screen video
        val controller = WindowInsetsControllerCompat(window, binding.splashRoot)
        controller.hide(WindowInsetsCompat.Type.systemBars())

        binding.stageTwoContainer.alpha = 0f
        binding.stageTwoContainer.visibility = View.VISIBLE

        val player = mediaPlayer
        if (player == null) {
            navigateToHome()
            return
        }

        // Ensure surface is attached right before playback starts
        if (videoSurface == null && binding.videoTextureView.isAvailable) {
            binding.videoTextureView.surfaceTexture?.let { st ->
                videoSurface = Surface(st)
                player.setSurface(videoSurface)
            }
        }
        applyCenterCropTransform()
        runCatching { player.start() }.onFailure {
            navigateToHome()
            return
        }

        // Crossfade simultaneously so there is zero black screen or white flash
        binding.stageTwoContainer.animate()
            .alpha(1f)
            .setDuration(420L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        binding.stageOneContainer.animate()
            .alpha(0f)
            .setDuration(420L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                binding.sunriseView.stopAnimations()
                binding.stageOneContainer.visibility = View.GONE
            }
            .start()

        // Reveal subtle minimal cross skip icon gently after 1s
        binding.btnSkipVideo.alpha = 0f
        binding.btnSkipVideo.visibility = View.VISIBLE
        binding.btnSkipVideo.animate()
            .alpha(0.55f)
            .setStartDelay(1000L)
            .setDuration(350L)
            .start()

        // Safety fallback watchdog so Stage 2 can never hang permanently
        val expectedDuration = runCatching { player.duration }.getOrDefault(0)
        val timeoutMs = if (expectedDuration in 1000..25000) expectedDuration + 2500L else 12000L
        mainHandler.postDelayed(videoWatchdogRunnable, timeoutMs)
    }

    private fun applyCenterCropTransform() {
        val viewW = binding.videoTextureView.width.toFloat()
        val viewH = binding.videoTextureView.height.toFloat()
        val vidW = videoWidth.toFloat()
        val vidH = videoHeight.toFloat()
        if (viewW <= 0f || viewH <= 0f || vidW <= 0f || vidH <= 0f) return

        // Undo TextureView default stretch back to aspect ratio, then apply uniform Center-Crop fill
        val scale = max(viewW / vidW, viewH / vidH)
        val scaledW = vidW * scale
        val scaledH = vidH * scale

        val matrix = Matrix()
        matrix.setScale(scaledW / viewW, scaledH / viewH, viewW / 2f, viewH / 2f)
        binding.videoTextureView.setTransform(matrix)
    }

    private fun navigateToHome() {
        if (hasNavigatedHome) return
        hasNavigatedHome = true
        currentStage = Stage.DONE

        mainHandler.removeCallbacksAndMessages(null)
        binding.sunriseView.stopAnimations()
        releaseMediaPlayer()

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

    // ========== TextureView.SurfaceTextureListener ==========

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        videoSurface?.release()
        videoSurface = Surface(surface)
        runCatching {
            mediaPlayer?.setSurface(videoSurface)
        }
        applyCenterCropTransform()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        applyCenterCropTransform()
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        runCatching { mediaPlayer?.setSurface(null) }
        videoSurface?.release()
        videoSurface = null
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    // ========== Lifecycle Handling ==========

    override fun onPause() {
        super.onPause()
        val player = mediaPlayer
        if (currentStage == Stage.STAGE_TWO && player != null) {
            runCatching {
                if (player.isPlaying) {
                    pausedPositionMs = player.currentPosition
                    player.pause()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val player = mediaPlayer
        if (currentStage == Stage.STAGE_TWO && !hasNavigatedHome && player != null && videoPrepared) {
            runCatching {
                if (!player.isPlaying) {
                    if (pausedPositionMs > 0) {
                        player.seekTo(pausedPositionMs)
                    }
                    player.start()
                }
            }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        binding.sunriseView.stopAnimations()
        releaseMediaPlayer()
        super.onDestroy()
    }

    private fun releaseMediaPlayer() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { videoSurface?.release() }
        videoSurface = null
        runCatching { assetFd?.close() }
        assetFd = null
    }
}
