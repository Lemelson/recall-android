package com.recall.android.data.services

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.recall.android.domain.repository.HapticsService

/**
 * Tactile feedback service backed by Android [VibratorManager] (API 31+) / [Vibrator] (API 26-30).
 */
class AndroidHapticsService(
    context: Context,
    @Volatile override var isEnabled: Boolean = true,
) : HapticsService {
    private val appContext = context.applicationContext

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    override fun impact(style: HapticsService.Impact) {
        if (!isEnabled) return
        val effect = when (style) {
            HapticsService.Impact.LIGHT -> predefinedOrOneShot(VibrationEffect.EFFECT_TICK, 12L, 80)
            HapticsService.Impact.MEDIUM -> predefinedOrOneShot(VibrationEffect.EFFECT_CLICK, 20L, 140)
            HapticsService.Impact.HEAVY -> predefinedOrOneShot(VibrationEffect.EFFECT_HEAVY_CLICK, 32L, 220)
            HapticsService.Impact.SOFT -> VibrationEffect.createOneShot(14L, 65)
            HapticsService.Impact.RIGID -> VibrationEffect.createOneShot(18L, 200)
        }
        vibrate(effect)
    }

    override fun selection() {
        if (!isEnabled) return
        vibrate(predefinedOrOneShot(VibrationEffect.EFFECT_TICK, 10L, 70))
    }

    override fun notify(type: HapticsService.Notify) {
        if (!isEnabled) return
        val effect = when (type) {
            HapticsService.Notify.SUCCESS ->
                VibrationEffect.createWaveform(longArrayOf(0L, 18L, 45L, 28L), intArrayOf(0, 120, 0, 200), -1)
            HapticsService.Notify.WARNING ->
                VibrationEffect.createWaveform(longArrayOf(0L, 24L, 55L, 24L), intArrayOf(0, 160, 0, 160), -1)
            HapticsService.Notify.ERROR ->
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 30L, 40L, 30L, 40L, 40L),
                    intArrayOf(0, 220, 0, 200, 0, 240),
                    -1,
                )
        }
        vibrate(effect)
    }

    private fun predefinedOrOneShot(predefinedId: Int, durationMs: Long, amplitude: Int): VibrationEffect =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(predefinedId)
        } else {
            VibrationEffect.createOneShot(durationMs, amplitude)
        }

    @SuppressLint("MissingPermission")
    private fun vibrate(effect: VibrationEffect) {
        val vib = vibrator ?: return
        runCatching {
            if (vib.hasVibrator()) {
                vib.vibrate(effect)
            }
        }
    }
}
