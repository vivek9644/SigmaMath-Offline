package com.sigmamath.solver.lens

import android.content.Context
import com.sigmamath.solver.core.audio.AudioTutorEngine
import com.sigmamath.solver.core.util.Logger

/**
 * OverlayAudioBridge: Manages the AudioTutorEngine lifecycle, voice output,
 * and text-to-speech synchronization for floating overlay surfaces.
 */
class OverlayAudioBridge(private val context: Context) {

    companion object {
        private const val TAG = "OverlayAudioBridge"
    }

    private var audioTutorEngine: AudioTutorEngine? = null

    fun getEngine(): AudioTutorEngine {
        return audioTutorEngine ?: AudioTutorEngine(context).also {
            audioTutorEngine = it
        }
    }

    fun stop() {
        try {
            audioTutorEngine?.stop()
        } catch (e: Exception) {
            Logger.e("Error stopping AudioTutorEngine", e, TAG)
        }
    }

    fun destroy() {
        try {
            audioTutorEngine?.stop()
            audioTutorEngine?.shutdown()
            audioTutorEngine = null
        } catch (e: Exception) {
            Logger.e("Error destroying AudioTutorEngine", e, TAG)
        }
    }
}
