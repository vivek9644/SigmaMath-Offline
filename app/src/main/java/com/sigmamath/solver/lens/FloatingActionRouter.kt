package com.sigmamath.solver.lens

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import com.sigmamath.solver.core.util.Logger

/**
 * Universal Action IDs for SigmaMath Floating Control Hub.
 */
enum class FloatingAction {
    CAPTURE,        // 📷 Screen Capture / OCR Area Snip
    SOLVE,          // 🧮 Math Solver (In-place equation input)
    HANDWRITING,    // ✍️ Handwriting Scratchpad (Draw math with finger)
    CLIPBOARD,      // 📋 Clipboard Math Extraction & Solve
    FORMULA,        // 📐 Formula Directory
    VOLUME,         // 🔊 Native System Volume Panel
    MORE,           // ⋮ More Tools Panel
    HISTORY,        // 📜 History (Recent Solved Problems)
    SETTINGS,       // ⚙️ Bubble Settings
    FULL_SCREEN_OCR // 📱 Full Screen OCR Scan
}

/**
 * Central Decoupled Action Dispatcher for Universal Floating Control Hub:
 * Routes UI actions to Offline OCR, Solver, Handwriting, Native Volume, etc.
 */
class FloatingActionRouter(
    private val service: FloatingSmartLensService,
    private val stateCoordinator: OverlayStateCoordinator,
    private val overlayWindowManager: OverlayWindowManager
) {
    companion object {
        private const val TAG = "FloatingActionRouter"
    }

    fun execute(action: FloatingAction, targetText: String = "") {
        val isHi = stateCoordinator.getLanguage() == "hi"
        val textToProcess = targetText.ifBlank { stateCoordinator.equation.value }.trim()

        when (action) {
            FloatingAction.CAPTURE -> {
                service.startAreaSnip()
            }
            FloatingAction.SOLVE -> {
                if (textToProcess.isNotBlank()) {
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.SOLUTION_DIALOG
                    service.updateHubDimensions(FloatingOverlayMode.SOLUTION_DIALOG)
                    stateCoordinator.executeSolve(textToProcess)
                } else {
                    stateCoordinator.overlayMode.value = FloatingOverlayMode.QUICK_MENU
                    service.updateHubDimensions(FloatingOverlayMode.QUICK_MENU)
                }
            }
            FloatingAction.HANDWRITING -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.HANDWRITING_CANVAS
                service.updateHubDimensions(FloatingOverlayMode.HANDWRITING_CANVAS)
            }
            FloatingAction.CLIPBOARD -> {
                service.performClipboardSolve()
            }
            FloatingAction.FORMULA -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.FORMULAS_SHEET
                service.updateHubDimensions(FloatingOverlayMode.FORMULAS_SHEET)
            }
            FloatingAction.VOLUME -> {
                triggerNativeVolumeControl()
            }
            FloatingAction.MORE -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.MORE_TOOLS
                service.updateHubDimensions(FloatingOverlayMode.MORE_TOOLS)
            }
            FloatingAction.HISTORY -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.WORKSPACE_MINI_OS
                service.updateHubDimensions(FloatingOverlayMode.WORKSPACE_MINI_OS)
            }
            FloatingAction.SETTINGS -> {
                stateCoordinator.overlayMode.value = FloatingOverlayMode.FLOATING_SETTINGS
                service.updateHubDimensions(FloatingOverlayMode.FLOATING_SETTINGS)
            }
            FloatingAction.FULL_SCREEN_OCR -> {
                service.performScreenScan()
            }
        }
    }

    /**
     * Native Volume Control Integration:
     * Triggers Android's native system volume slider directly on screen.
     * Architectural concept from "Volume Control: Native Volume" with zero duplicate UI!
     */
    fun triggerNativeVolumeControl() {
        try {
            val audioManager = service.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                audioManager.adjustSuggestedStreamVolume(
                    AudioManager.ADJUST_SAME,
                    AudioManager.USE_DEFAULT_STREAM_TYPE,
                    AudioManager.FLAG_SHOW_UI
                )
                service.closeHub()
            }
        } catch (e: Exception) {
            Logger.e("Failed to trigger native volume control", e, TAG)
            Toast.makeText(service, "Volume control unavailable", Toast.LENGTH_SHORT).show()
        }
    }
}
