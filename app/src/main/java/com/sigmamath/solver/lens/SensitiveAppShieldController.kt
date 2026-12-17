package com.sigmamath.solver.lens

import android.view.Choreographer
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Coordinates sensitive-app shielding, user pause state, and compositor VSYNC frame synchronization
 * so overlay windows detach cleanly over protected apps and never bleed into screen captures.
 */
internal class SensitiveAppShieldController {

    /**
     * Suspends until [frameCount] Choreographer VSYNC frames have completed so SurfaceFlinger
     * is guaranteed to have composited the hidden overlay state before screenshot capture.
     */
    suspend fun awaitCleanCompositorFrames(frameCount: Int = 2) {
        repeat(frameCount.coerceAtLeast(1)) {
            suspendCancellableCoroutine<Unit> { cont ->
                val callback = Choreographer.FrameCallback {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
                Choreographer.getInstance().postFrameCallback(callback)
                cont.invokeOnCancellation {
                    Choreographer.getInstance().removeFrameCallback(callback)
                }
            }
        }
        delay(45L)
    }

    fun isOverlayAllowed(
        isRunning: Boolean,
        isHiddenBySensitiveApp: Boolean,
        isPausedByUser: Boolean,
        isHiddenInOwnApp: Boolean = false
    ): Boolean {
        return isRunning && !isHiddenBySensitiveApp && !isPausedByUser && !isHiddenInOwnApp
    }
}
