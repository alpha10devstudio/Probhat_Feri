package com.alpha10.probhatferi.keyboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Reliable, low-latency keypress sound & haptic feedback controller.
 * Uses pre-synthesized short PCM clicks loaded in SoundPool (with AudioManager fallback)
 * and VibratorManager/Vibrator with USAGE_MEDIA attributes (API 33+) / AudioAttributes
 * (API 26-32) so the keyboard's own vibration toggle works reliably even when system-wide
 * touch feedback is muted on Android 13+ / Samsung One UI, while gracefully no-oping on
 * devices without vibration hardware.
 */
class KeyFeedbackController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager by lazy {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val defaultVib = vm?.defaultVibrator
                if (defaultVib != null && defaultVib.hasVibrator()) {
                    defaultVib
                } else {
                    @Suppress("DEPRECATION")
                    (appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.takeIf { it.hasVibrator() }
                }
            } else {
                @Suppress("DEPRECATION")
                (appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.takeIf { it.hasVibrator() }
            }
        }.getOrNull()
    }
    private val hasHardwareVibrator: Boolean by lazy {
        runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
    }
    private val hasVibratePermission: Boolean by lazy {
        runCatching {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.VIBRATE
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }
    private val hasAmplitudeControl: Boolean by lazy {
        runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (vibrator?.hasAmplitudeControl() == true)
        }.getOrDefault(false)
    }

    private var soundPool: SoundPool? = null
    private var stdSoundId: Int = 0
    private var spaceSoundId: Int = 0
    private var modSoundId: Int = 0

    @Volatile
    private var stdLoaded = false
    @Volatile
    private var spaceLoaded = false
    @Volatile
    private var modLoaded = false
    @Volatile
    private var released = false

    private var lastSoundAtMs = 0L
    private var lastHapticAtMs = 0L
    private val initExecutor = Executors.newSingleThreadExecutor()

    init {
        initSoundPoolAsync()
    }

    private fun initSoundPoolAsync() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val pool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()

        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                when (sampleId) {
                    stdSoundId -> stdLoaded = true
                    spaceSoundId -> spaceLoaded = true
                    modSoundId -> modLoaded = true
                }
            }
        }
        soundPool = pool

        initExecutor.execute {
            if (released) return@execute
            runCatching {
                val dir = appContext.noBackupFilesDir ?: appContext.cacheDir
                val stdFile = ensureClickWav(dir, "kf_std_v1.wav", freqHz = 1150.0, decay = 290.0, gain = 0.30)
                val spaceFile = ensureClickWav(dir, "kf_space_v1.wav", freqHz = 760.0, decay = 240.0, gain = 0.34)
                val modFile = ensureClickWav(dir, "kf_mod_v1.wav", freqHz = 940.0, decay = 270.0, gain = 0.30)

                if (!released) {
                    stdSoundId = pool.load(stdFile.absolutePath, 1)
                    spaceSoundId = pool.load(spaceFile.absolutePath, 1)
                    modSoundId = pool.load(modFile.absolutePath, 1)
                }
            }
        }
    }

    fun playKeySound(soundEffect: Int) {
        if (released) return
        val am = audioManager
        if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastSoundAtMs < MIN_GAP_MS) return
        lastSoundAtMs = now

        val pool = soundPool
        val (sampleId, loaded) = when (soundEffect) {
            AudioManager.FX_KEYPRESS_SPACEBAR -> spaceSoundId to spaceLoaded
            AudioManager.FX_KEYPRESS_DELETE,
            AudioManager.FX_KEYPRESS_RETURN -> modSoundId to modLoaded
            else -> stdSoundId to stdLoaded
        }

        if (pool != null && loaded && sampleId != 0) {
            val sysMax = am?.getStreamMaxVolume(AudioManager.STREAM_SYSTEM)?.coerceAtLeast(1) ?: 7
            val sysCur = am?.getStreamVolume(AudioManager.STREAM_SYSTEM) ?: sysMax
            val vol = ((sysCur.toFloat() / sysMax.toFloat()) * 0.72f).coerceIn(0.18f, 0.78f)
            pool.play(sampleId, vol, vol, 1, 0, 1.0f)
        } else {
            runCatching { am?.playSoundEffect(soundEffect, 0.65f) }
        }
    }

    fun playKeyVibration(view: View) {
        if (released) return

        val now = SystemClock.uptimeMillis()
        if (now - lastHapticAtMs < MIN_GAP_MS) return
        lastHapticAtMs = now

        val vib = vibrator
        if (vib != null && hasHardwareVibrator && hasVibratePermission) {
            val didVibrate = runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                        val amplitude = if (hasAmplitudeControl) {
                            KEY_VIBRATION_AMPLITUDE
                        } else {
                            VibrationEffect.DEFAULT_AMPLITUDE
                        }
                        val effect = VibrationEffect.createOneShot(KEY_VIBRATION_MS, amplitude)
                        // USAGE_MEDIA ensures the keyboard's Vibration Feedback toggle stays active
                        // even when the OS Touch Feedback / Samsung One UI system haptic toggle is off.
                        val attrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_MEDIA)
                            .build()
                        vib.vibrate(effect, attrs)
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amplitude = if (hasAmplitudeControl) {
                            KEY_VIBRATION_AMPLITUDE
                        } else {
                            VibrationEffect.DEFAULT_AMPLITUDE
                        }
                        val effect = VibrationEffect.createOneShot(KEY_VIBRATION_MS, amplitude)
                        val audioAttrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        @Suppress("DEPRECATION")
                        vib.vibrate(effect, audioAttrs)
                    }
                    else -> {
                        val audioAttrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        @Suppress("DEPRECATION")
                        vib.vibrate(KEY_VIBRATION_MS, audioAttrs)
                    }
                }
                true
            }.getOrDefault(false)
            if (didVibrate) return
        }

        // Graceful view-level fallback (never throws even if device lacks vibrator)
        if (hasHardwareVibrator) {
            runCatching {
                @Suppress("DEPRECATION")
                view.performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                )
            }
        }
    }

    val isVibratorAvailable: Boolean
        get() = hasHardwareVibrator

    fun release() {
        if (released) return
        released = true
        runCatching { soundPool?.release() }
        soundPool = null
        runCatching { initExecutor.shutdownNow() }
    }

    private fun ensureClickWav(
        dir: File,
        filename: String,
        freqHz: Double,
        decay: Double,
        gain: Double
    ): File {
        val file = File(dir, filename)
        if (file.exists() && file.length() > 44L) return file

        val sampleRate = 22050
        val durationSec = 0.015
        val numSamples = (sampleRate * durationSec).toInt()
        val dataBytes = numSamples * 2
        val totalBytes = 44 + dataBytes
        val out = ByteArray(totalBytes)

        fun writeStr(offset: Int, s: String) {
            for (i in s.indices) out[offset + i] = s[i].code.toByte()
        }
        fun writeIntLE(offset: Int, v: Int) {
            out[offset] = (v and 0xFF).toByte()
            out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            out[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun writeShortLE(offset: Int, v: Int) {
            out[offset] = (v and 0xFF).toByte()
            out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        }

        writeStr(0, "RIFF")
        writeIntLE(4, 36 + dataBytes)
        writeStr(8, "WAVE")
        writeStr(12, "fmt ")
        writeIntLE(16, 16)
        writeShortLE(20, 1)
        writeShortLE(22, 1)
        writeIntLE(24, sampleRate)
        writeIntLE(28, sampleRate * 2)
        writeShortLE(32, 2)
        writeShortLE(34, 16)
        writeStr(36, "data")
        writeIntLE(40, dataBytes)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate.toDouble()
            val env = exp(-t * decay)
            val tone = sin(2.0 * PI * freqHz * t) + 0.35 * sin(2.0 * PI * (freqHz * 2.15) * t)
            val sample = (tone * env * gain * 32767.0).toInt().coerceIn(-32767, 32767)
            writeShortLE(44 + i * 2, sample)
        }

        FileOutputStream(file).use { it.write(out) }
        return file
    }

    companion object {
        private const val MIN_GAP_MS = 18L
        private const val KEY_VIBRATION_MS = 30L
        private const val KEY_VIBRATION_AMPLITUDE = 220
    }
}
