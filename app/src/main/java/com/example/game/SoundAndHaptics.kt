package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.WeaponCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Offline synthesized sound FX and haptic engine (no external audio assets required).
 */
class SoundAndHaptics(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    fun playShot(category: WeaponCategory) {
        if (soundEnabled) {
            val (durationMs, startFreq, endFreq, noiseMix) = when (category) {
                WeaponCategory.PISTOL -> Quad(85, 860.0, 180.0, 0.35)
                WeaponCategory.SMG -> Quad(60, 1020.0, 260.0, 0.40)
                WeaponCategory.ASSAULT -> Quad(95, 740.0, 150.0, 0.45)
                WeaponCategory.SHOTGUN -> Quad(160, 420.0, 75.0, 0.72)
                WeaponCategory.LMG -> Quad(110, 620.0, 130.0, 0.55)
                WeaponCategory.LAUNCHER -> Quad(240, 320.0, 58.0, 0.65)
            }
            playSynth(durationMs, startFreq, endFreq, noiseMix, 0.42)
        }
        vibrate(if (category == WeaponCategory.SHOTGUN || category == WeaponCategory.LAUNCHER) 45L else 22L, 170)
    }

    fun playHit(headshot: Boolean) {
        if (soundEnabled) {
            if (headshot) {
                playSynth(110, 1550.0, 2200.0, 0.05, 0.38)
            } else {
                playSynth(55, 1180.0, 900.0, 0.08, 0.28)
            }
        }
        if (headshot) vibrate(35L, 220)
    }

    fun playExplosion() {
        if (soundEnabled) {
            scope.launch {
                // Layered heavy bass boom + debris crackle tail
                emitToneBlocking(160, 175.0, 42.0, 0.78, 0.62)
                emitToneBlocking(260, 95.0, 28.0, 0.90, 0.44)
            }
        }
        vibrate(115L, 255)
    }

    fun playThrow() {
        if (soundEnabled) {
            playSynth(130, 280.0, 620.0, 0.55, 0.30)
        }
        vibrate(28L, 140)
    }

    fun playGrenadeBounce() {
        if (soundEnabled) {
            playSynth(65, 520.0, 190.0, 0.32, 0.24)
        }
        vibrate(14L, 95)
    }

    fun playFlashBurst() {
        if (soundEnabled) {
            scope.launch {
                // Sharp flash pop + brief high tactical ring
                emitToneBlocking(120, 2400.0, 180.0, 0.75, 0.52)
                emitToneBlocking(320, 2650.0, 2450.0, 0.04, 0.20)
            }
        }
        vibrate(85L, 235)
    }

    fun playFlashToggle(enabled: Boolean) {
        if (soundEnabled) {
            if (enabled) playSynth(55, 920.0, 1380.0, 0.05, 0.22)
            else playSynth(45, 760.0, 480.0, 0.05, 0.18)
        }
        vibrate(18L, 110)
    }

    fun playBossPhaseAlert() {
        if (soundEnabled) {
            scope.launch {
                emitToneBlocking(130, 310.0, 620.0, 0.22, 0.40)
                emitToneBlocking(180, 620.0, 240.0, 0.30, 0.44)
            }
        }
        vibrate(110L, 255)
    }

    fun playEmp() {
        if (soundEnabled) {
            scope.launch {
                emitToneBlocking(180, 1650.0, 140.0, 0.25, 0.45)
                emitToneBlocking(180, 360.0, 72.0, 0.40, 0.32)
            }
        }
        vibrate(80L, 215)
    }

    fun playReload() {
        if (soundEnabled) {
            playSynth(75, 420.0, 680.0, 0.12, 0.24)
        }
        vibrate(25L, 120)
    }

    fun playBombTick() {
        if (soundEnabled) {
            playSynth(50, 1480.0, 1480.0, 0.0, 0.22)
        }
    }

    fun playVictory() {
        if (soundEnabled) {
            scope.launch {
                val notes = listOf(523.25, 659.25, 783.99, 1046.5)
                for (f in notes) {
                    emitToneBlocking(120, f, f * 1.01, 0.0, 0.3)
                }
            }
        }
        vibrate(60L, 200)
    }

    fun playDropOpen() {
        if (soundEnabled) {
            scope.launch {
                emitToneBlocking(95, 440.0, 880.0, 0.08, 0.32)
                emitToneBlocking(150, 880.0, 1320.0, 0.05, 0.35)
            }
        }
        vibrate(55L, 210)
    }

    fun playDamage() {
        if (soundEnabled) {
            playSynth(120, 210.0, 85.0, 0.4, 0.36)
        }
        vibrate(50L, 240)
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        if (!hapticsEnabled) return
        try {
            val vib = vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Safe no-op on devices without vibrator.
        }
    }

    private fun playSynth(
        durationMs: Int,
        startFreq: Double,
        endFreq: Double,
        noiseMix: Double,
        volume: Double
    ) {
        scope.launch {
            emitToneBlocking(durationMs, startFreq, endFreq, noiseMix, volume)
        }
    }

    private fun emitToneBlocking(
        durationMs: Int,
        startFreq: Double,
        endFreq: Double,
        noiseMix: Double,
        volume: Double
    ) {
        try {
            val numSamples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(numSamples)
            var phase = 0.0
            for (i in 0 until numSamples) {
                val t = i.toDouble() / numSamples.toDouble()
                val freq = startFreq + (endFreq - startFreq) * t
                phase += (2.0 * PI * freq) / sampleRate
                val tone = sin(phase)
                val noise = Random.nextDouble(-1.0, 1.0)
                val env = exp(-4.2 * t)
                val sample = ((tone * (1.0 - noiseMix)) + (noise * noiseMix)) * env * volume
                pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            try {
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 25L)
            } finally {
                track.release()
            }
        } catch (_: Exception) {
            // Safe ignore if audio device is unavailable.
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
