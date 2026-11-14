package com.sigmamath.solver.core.util

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Battery-Aware Haptic Feedback System
 * Provides smart, power-efficient vibrations with system-level optimizations,
 * battery percentage detection, power-saver mode throttling, and multi-version Android support.
 */
object AppHaptics {

    private const val TAG = "AppHaptics"

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    var strength: String = "medium"

    /**
     * Get system vibrator service with multi-API support (Android 12+ VibratorManager / Legacy Vibrator)
     */
    fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to obtain vibrator service", e)
            null
        }
    }

    /**
     * Inspect battery capacity and power saving mode to optimize haptic battery consumption
     */
    private fun getBatteryPercentage(context: Context): Int {
        return try {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        } catch (e: Exception) {
            100
        }
    }

    private fun isPowerSaveMode(context: Context): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isPowerSaveMode == true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Computes the effective haptic strength based on current battery level and user preferences.
     */
    private fun resolveEffectiveStrength(context: Context, baseStrength: String): String? {
        if (!isEnabled) return null

        val batteryPercent = getBatteryPercentage(context)
        val isPowerSaving = isPowerSaveMode(context)

        // Disable haptics when battery is critically low (< 10%) to preserve system life
        if (batteryPercent < 10) {
            return null
        }

        // Throttle to "light" if battery is low (< 20%) or device is in battery saver mode
        if (batteryPercent < 20 || isPowerSaving) {
            return "light"
        }

        return baseStrength
    }

    /**
     * Standard subtle tick (keypad taps, slider increments, minor toggles)
     */
    fun tick(context: Context) {
        val effectiveStrength = resolveEffectiveStrength(context, strength) ?: return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (effectiveStrength) {
                    "light" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    "strong" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }
                vibrator.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val duration = when (effectiveStrength) {
                    "light" -> 10L
                    "strong" -> 30L
                    else -> 18L
                }
                val amplitude = when (effectiveStrength) {
                    "light" -> 60
                    "strong" -> 255
                    else -> 140
                }
                vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(15L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed in tick", e)
        }
    }

    /**
     * Standard button click
     */
    fun click(context: Context) {
        val effectiveStrength = resolveEffectiveStrength(context, strength) ?: return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (effectiveStrength) {
                    "light" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    "strong" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }
                vibrator.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val duration = when (effectiveStrength) {
                    "light" -> 15L
                    "strong" -> 40L
                    else -> 25L
                }
                vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed in click", e)
        }
    }

    /**
     * Heavy interaction click (solve math, capture image, scan sheet)
     */
    fun heavyClick(context: Context) {
        val effectiveStrength = resolveEffectiveStrength(context, "strong") ?: return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = if (effectiveStrength == "light") {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                } else {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                }
                vibrator.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(50L, 220))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(35L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed in heavyClick", e)
        }
    }

    /**
     * Math solution found / successful operation
     */
    fun success(context: Context) {
        val effectiveStrength = resolveEffectiveStrength(context, strength) ?: return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 20, 60, 25)
                val amplitudes = intArrayOf(0, 150, 0, 200)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 25, 50, 30), -1)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed in success", e)
        }
    }

    /**
     * Error / Invalid formula feedback
     */
    fun error(context: Context) {
        if (!isEnabled) return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 40, 40, 40)
                val amplitudes = intArrayOf(0, 180, 0, 180)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 40, 40, 40), -1)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed in error", e)
        }
    }
}
