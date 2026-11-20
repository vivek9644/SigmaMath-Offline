package com.sigmamath.solver.lens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.sigmamath.solver.core.util.Logger

/**
 * Transparent permission bridge Activity used strictly on Android 8, 9 & 10 (API 26–29)
 * to obtain one-time user consent for [LegacyScreenCaptureManager] when Accessibility
 * `takeScreenshot()` is unavailable.
 */
class ScreenCapturePermissionActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ScreenCapturePermAct"
    }

    private var hasDeliveredResult = false

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        hasDeliveredResult = true
        LegacyScreenCaptureManager.onPermissionResult(
            context = applicationContext,
            resultCode = result.resultCode,
            data = result.data
        )
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            if (manager == null) {
                deliverCancelledAndFinish()
                return
            }
            captureLauncher.launch(manager.createScreenCaptureIntent())
        } catch (e: Exception) {
            Logger.e("Failed to launch MediaProjection consent intent", e, TAG)
            deliverCancelledAndFinish()
        }
    }

    private fun deliverCancelledAndFinish() {
        if (!hasDeliveredResult) {
            hasDeliveredResult = true
            LegacyScreenCaptureManager.onPermissionResult(
                context = applicationContext,
                resultCode = Activity.RESULT_CANCELED,
                data = null
            )
        }
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        if (!hasDeliveredResult) {
            hasDeliveredResult = true
            LegacyScreenCaptureManager.onPermissionResult(
                context = applicationContext,
                resultCode = Activity.RESULT_CANCELED,
                data = null
            )
        }
        super.onDestroy()
    }
}
