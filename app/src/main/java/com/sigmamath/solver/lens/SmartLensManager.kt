package com.sigmamath.solver.lens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import com.sigmamath.solver.core.util.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Represents structured permission states for Floating Lens Assistant.
 */
data class PermissionState(
    val hasOverlay: Boolean = false,
    val hasAccessibility: Boolean = false,
    val isBatteryIgnored: Boolean = false,
    val oemManufacturer: String = "",
    val isLoading: Boolean = false
) {
    val isAllGranted: Boolean get() = hasOverlay && hasAccessibility
}

/**
 * Manages Smart Math Lens lifecycle, overlay permissions, and accessibility state.
 */
object SmartLensManager {

    private const val TAG = "SmartLensManager"

    private val _isLensActive = MutableStateFlow(false)
    val isLensActive: StateFlow<Boolean> = _isLensActive.asStateFlow()

    private val _permissionState = MutableStateFlow(PermissionState())
    val permissionState: StateFlow<PermissionState> = _permissionState.asStateFlow()

    fun updateLensActive(active: Boolean) {
        _isLensActive.value = active
    }

    /**
     * Refreshes permission states asynchronously and updates StateFlow safely.
     */
    fun refreshPermissionState(context: Context) {
        val overlayGranted = isOverlayPermissionGranted(context)
        val accessibilityGranted = isAccessibilityServiceEnabled(context)
        val batteryIgnored = isBatteryOptimizationIgnored(context)
        val oem = getDeviceManufacturer()
        _permissionState.value = PermissionState(
            hasOverlay = overlayGranted,
            hasAccessibility = accessibilityGranted,
            isBatteryIgnored = batteryIgnored,
            oemManufacturer = oem,
            isLoading = false
        )
        _isLensActive.value = FloatingSmartLensService.isRunning
    }

    /**
     * Checks whether SYSTEM_ALERT_WINDOW (Display over other apps) permission is granted.
     */
    fun isOverlayPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    /**
     * Opens system settings for Display over other apps.
     */
    fun openOverlaySettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Checks whether the SmartLensAccessibilityService is enabled.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedServiceName = "${context.packageName}/${SmartLensAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)

        while (colonSplitter.hasNext()) {
            val componentName = colonSplitter.next()
            if (componentName.equals(expectedServiceName, ignoreCase = true) ||
                componentName.contains(SmartLensAccessibilityService::class.java.simpleName, ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Opens accessibility settings.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Starts the Floating Smart Math Lens Foreground Service.
     */
    fun startLensService(context: Context): Boolean {
        if (!isOverlayPermissionGranted(context)) {
            Logger.w("Cannot start Floating Lens: Overlay permission missing", TAG)
            openOverlaySettings(context)
            return false
        }

        try {
            val intent = Intent(context, FloatingSmartLensService::class.java).apply {
                action = FloatingSmartLensService.ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            _isLensActive.value = true
            Logger.i("Floating Smart Lens service started", TAG)
            return true
        } catch (e: Exception) {
            Logger.e("Failed to start FloatingSmartLensService", e, TAG)
            return false
        }
    }

    /**
     * Stops the Floating Smart Math Lens Foreground Service.
     */
    fun stopLensService(context: Context) {
        try {
            val intent = Intent(context, FloatingSmartLensService::class.java).apply {
                action = FloatingSmartLensService.ACTION_STOP
            }
            context.startService(intent)
            _isLensActive.value = false
            Logger.i("Floating Smart Lens service stopped", TAG)
        } catch (e: Exception) {
            Logger.e("Failed to stop FloatingSmartLensService", e, TAG)
        }
    }

    // ==========================================
    // OEM COMPATIBILITY & BATTERY WHITELISTING
    // ==========================================
    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        return InputIntelligenceManager.OEMAutoStartHelper.isBatteryOptimizationIgnored(context)
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        try {
            val intent = InputIntelligenceManager.OEMAutoStartHelper.createIgnoreBatteryOptimizationsIntent(context)
            context.startActivity(intent)
        } catch (e: Exception) {
            Logger.e("Failed to launch battery optimization request", e, TAG)
        }
    }

    fun openOEMAutoStartSettings(context: Context): Boolean {
        return InputIntelligenceManager.OEMAutoStartHelper.openOEMAutoStartSettings(context)
    }

    fun getDeviceManufacturer(): String {
        return InputIntelligenceManager.OEMAutoStartHelper.getDeviceManufacturer()
    }
}
