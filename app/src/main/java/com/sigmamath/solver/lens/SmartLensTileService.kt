package com.sigmamath.solver.lens

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.R
import com.sigmamath.solver.core.util.Logger

/**
 * Android Quick Settings Tile ("SigmaMath Lens"):
 * Lets users toggle the Floating Smart Math Lens ON or OFF with 1 tap from the
 * system status-bar shade — ideal when switching to strict Banking, Govt, or AI apps.
 */
class SmartLensTileService : TileService() {

    companion object {
        private const val TAG = "SmartLensTile"

        fun requestTileSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, SmartLensTileService::class.java)
                )
            } catch (e: Exception) {
                Logger.d("Quick Settings tile sync skipped: ${e.message}", TAG)
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val currentlyActive = FloatingSmartLensService.isRunning && !FloatingSmartLensService.isPausedByUser
        if (currentlyActive) {
            FloatingSmartLensService.stopService(applicationContext)
            refreshTileState(expectedActive = false, expectedPaused = false)
        } else {
            if (Settings.canDrawOverlays(applicationContext)) {
                FloatingSmartLensService.startService(applicationContext)
                refreshTileState(expectedActive = true, expectedPaused = false)
            } else {
                // Open SigmaMath so the user can grant overlay permission safely
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = PendingIntent.getActivity(
                        applicationContext,
                        2048,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    launchLegacyStartActivityAndCollapse(intent)
                }
                refreshTileState(expectedActive = false, expectedPaused = false)
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchLegacyStartActivityAndCollapse(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private fun refreshTileState(
        expectedActive: Boolean? = null,
        expectedPaused: Boolean? = null
    ) {
        val tile = qsTile ?: return
        val isPaused = expectedPaused ?: (FloatingSmartLensService.isRunning && FloatingSmartLensService.isPausedByUser)
        val isActive = expectedActive ?: (FloatingSmartLensService.isRunning && !FloatingSmartLensService.isPausedByUser)
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.qs_tile_smart_lens_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isPaused -> getString(R.string.qs_tile_smart_lens_paused)
                isActive -> getString(R.string.qs_tile_smart_lens_on)
                else -> getString(R.string.qs_tile_smart_lens_off)
            }
        }
        tile.updateTile()
    }
}
