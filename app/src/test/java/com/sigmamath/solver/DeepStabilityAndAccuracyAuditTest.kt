package com.sigmamath.solver

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.lens.EdgeDockHandleView
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.lens.LensGestureController
import com.sigmamath.solver.lens.OverlayWindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Automated Deep Stability, Stress, Math Accuracy & Play Policy Consistency Suite.
 * Implements key automated verification scenarios from SigmaMath's Safe Development Protocol.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeepStabilityAndAccuracyAuditTest {

    private lateinit var context: Context
    private lateinit var windowManager: OverlayWindowManager
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        windowManager = OverlayWindowManager(context)
        windowManager.saveEdgeSnapEnabled(true)
        scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun dispatchTouch(view: View, action: Int, rawX: Float, rawY: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, rawX, rawY, 0)
        try {
            view.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun findRepoRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(5) {
            if (dir != null && File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir?.parentFile
        }
        return null
    }

    // 1. 100x Bubble Drag & Release Stress Test
    @Test
    fun test01_hundredBubbleDragAndReleaseCycles_zeroDuplicateStatesOrOutOfBounds() {
        var dragStarts = 0
        var drops = 0
        var clicks = 0
        var longPresses = 0
        var hoverEnterCount = 0
        var hoverExitCount = 0

        val cb = object : LensGestureController.Callbacks {
            override fun onBubbleClicked() { clicks++ }
            override fun onBubbleLongPressed() { longPresses++ }
            override fun onBubbleDragStarted() { dragStarts++ }
            override fun onBubbleDragMoved(rawX: Float, rawY: Float) {}
            override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) { drops++ }
            override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {
                if (isHover) hoverEnterCount++ else hoverExitCount++
            }
        }

        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        val lensPx = controller.getLensSizePx()
        repeat(100) { i ->
            val startX = 120f + (i % 5) * 40f
            val startY = 400f + (i % 6) * 60f
            val endX = 320f + (i % 7) * 55f
            val endY = 300f + (i % 8) * 70f

            dispatchTouch(bubble, MotionEvent.ACTION_DOWN, startX, startY)
            dispatchTouch(bubble, MotionEvent.ACTION_MOVE, endX, endY)
            assertTrue("Cycle $i must be in dragging state", controller.isDragging)
            assertTrue(params.x >= windowManager.cutoutInsetLeft)
            assertTrue(params.x + lensPx <= windowManager.screenWidth - windowManager.cutoutInsetRight)

            dispatchTouch(bubble, MotionEvent.ACTION_UP, endX, endY)
            assertFalse("Cycle $i must exit dragging cleanly", controller.isDragging)
        }

        assertEquals(100, dragStarts)
        assertEquals(100, drops)
        assertEquals(100, hoverEnterCount)
        assertEquals(100, hoverExitCount)
        assertEquals(0, clicks)
        assertEquals(0, longPresses)
        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
    }

    // 2. Rapid Consecutive Bubble Taps Stress Test
    @Test
    fun test02_rapidConsecutiveBubbleTaps_stableClickCountWithoutStuckState() {
        var clicks = 0
        var drags = 0
        val cb = object : LensGestureController.Callbacks {
            override fun onBubbleClicked() { clicks++ }
            override fun onBubbleLongPressed() {}
            override fun onBubbleDragStarted() { drags++ }
            override fun onBubbleDragMoved(rawX: Float, rawY: Float) {}
            override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {}
            override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {}
        }

        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        repeat(30) {
            dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 140f, 460f)
            dispatchTouch(bubble, MotionEvent.ACTION_UP, 141f, 461f)
        }

        assertEquals(30, clicks)
        assertEquals(0, drags)
        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
    }

    // 3. Magnifier All 4 Corners & Screen Edges Clamping Stress Test
    @Test
    fun test03_magnifierAllFourCornersAndEdges_alwaysClampedInsideSafeScreenBounds() {
        val lensPx = windowManager.dpToPx(72f)
        val w = windowManager.screenWidth.toFloat()
        val h = windowManager.screenHeight.toFloat()
        val testPoints = listOf(
            0f to 0f,
            w / 2f to 0f,
            w to 0f,
            0f to h / 2f,
            w to h / 2f,
            0f to h,
            w / 2f to h,
            w to h
        )

        val minX = windowManager.cutoutInsetLeft
        val maxX = (windowManager.screenWidth - windowManager.cutoutInsetRight - lensPx).coerceAtLeast(minX)
        val minY = windowManager.cutoutInsetTop
        val maxY = (windowManager.screenHeight - windowManager.cutoutInsetBottom - lensPx).coerceAtLeast(minY)

        testPoints.forEach { (fx, fy) ->
            val pos = windowManager.computeMagnifierPosition(fx, fy, lensPx)
            assertTrue("windowX=${pos.windowX} out of bounds [$minX..$maxX] for ($fx,$fy)", pos.windowX in minX..maxX)
            assertTrue("windowY=${pos.windowY} out of bounds [$minY..$maxY] for ($fx,$fy)", pos.windowY in minY..maxY)
        }

        val topCenter = windowManager.computeMagnifierPosition(w / 2f, 0f, lensPx)
        assertTrue("Top edge must flip magnifier below finger", topCenter.isFlippedBelow)
    }

    // 4. App Switch, Sensitive Shield, TrimMemory & Rotation Lifecycle Stress
    @Test
    fun test04_foregroundAppSwitchAndSensitiveShieldStress_cleansTransientOverlaysWithoutLeaks() {
        val serviceController = Robolectric.buildService(FloatingSmartLensService::class.java).create()
        val service = serviceController.get()

        repeat(10) { idx ->
            FloatingSmartLensService.setOverlayHiddenBySensitiveApp(true)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(FloatingSmartLensService.isHiddenBySensitiveApp)

            FloatingSmartLensService.setOverlayHiddenBySensitiveApp(false)
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(FloatingSmartLensService.isHiddenBySensitiveApp)

            service.handleForegroundAppChanged(if (idx % 2 == 0) "com.whatsapp" else "com.android.chrome")
            service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
            service.onConfigurationChanged(Configuration(context.resources.configuration))
            shadowOf(Looper.getMainLooper()).idle()
        }

        serviceController.destroy()
        assertFalse(FloatingSmartLensService.isRunning)
        assertEquals(null, FloatingSmartLensService.activeInstance)
    }

    // 5. Edge Dock -> Tap Restore -> Direct Drag to Magnifier Loop (20 Cycles)
    @Test
    fun test05_edgeDockRestoreAndDirectDragLoop_twentyCyclesZeroDesync() {
        var restoreCount = 0
        var dragStarts = 0
        val cb = object : LensGestureController.Callbacks {
            override fun onBubbleClicked() {}
            override fun onBubbleLongPressed() {}
            override fun onBubbleDragStarted() { dragStarts++ }
            override fun onBubbleDragMoved(rawX: Float, rawY: Float) {}
            override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {}
            override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {}
            override fun onBubbleRestoredFromDock() { restoreCount++ }
        }

        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        repeat(20) {
            // Dock -> Single tap restore
            controller.dockBubbleToEdgeArrow(bubble, params)
            assertEquals(LensGestureController.BubbleVisualState.DOCKED_EDGE_ARROW, controller.currentState)
            dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 18f, 450f)
            dispatchTouch(bubble, MotionEvent.ACTION_UP, 19f, 451f)
            assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)

            // Dock -> Direct drag to Magnifier -> Release
            controller.dockBubbleToEdgeArrow(bubble, params)
            dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 18f, 450f)
            dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 300f, 450f)
            assertTrue(controller.isDragging)
            dispatchTouch(bubble, MotionEvent.ACTION_UP, 300f, 450f)
            assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
            assertTrue(controller.dockedEdge == EdgeDockHandleView.DockEdge.LEFT || controller.dockedEdge == EdgeDockHandleView.DockEdge.RIGHT)
        }

        assertEquals(20, restoreCount)
        assertEquals(20, dragStarts)
    }

    // 6. Verified Offline Math Solver Accuracy Dataset + Honest Fallback Check
    @Test
    fun test06_verifiedMathSolverAccuracyDataset_acrossAllMajorDomains() {
        SmartMathEngine.updateConfig(angleUnit = "DEG", decimalPrecision = 4, answerFormat = "FRACTION")

        val verifiedDataset = listOf(
            Triple("2 + 3 * 4", "en", listOf("14")),
            Triple("(15 - 3) / 4 + 7", "en", listOf("10")),
            Triple("2/3 + 1/6", "en", listOf("5/6", "0.8333")),
            Triple("25% of 200", "en", listOf("50")),
            Triple("3x - 7 = 14", "en", listOf("7")),
            Triple("x^2 - 7x + 12 = 0", "en", listOf("3", "4")),
            Triple("(x + 3)^2", "en", listOf("x²", "6x", "9")),
            Triple("det([2, 1; 5, 3])", "en", listOf("1")),
            Triple("sin(30) + cos(60)", "en", listOf("1")),
            Triple("log(1000)", "en", listOf("3")),
            Triple("d/dx(x^4)", "en", listOf("4x³", "4x^3")),
            Triple("∫(2x)dx", "en", listOf("x²", "+ C")),
            Triple("lim x->0 (sin(x)/x)", "en", listOf("1")),
            Triple("5!", "en", listOf("120")),
            Triple("A किसी काम को 6 दिन में और B 3 दिन में करता है तो दोनों मिलकर कितने दिन में करेंगे", "hi", listOf("2")),
            Triple("Find simple interest on principal 1000 at rate 10% for 2 years", "en", listOf("200"))
        )

        for ((query, lang, expectedTokens) in verifiedDataset) {
            val sol = SmartMathEngine.solve(query, lang)
            assertFalse("Expected verified offline solve for '$query' but got fallback", SmartMathEngine.isOfflineLimited(sol))
            val matched = expectedTokens.any { token -> sol.finalAnswer.contains(token) }
            assertTrue(
                "Unexpected answer for '$query': got '${sol.finalAnswer}', expected one of $expectedTokens",
                matched
            )
            assertTrue("Steps should be provided for '$query'", sol.steps.isNotEmpty())
        }

        // Unsupported / non-math inputs must return honest fallback instead of wrong math
        val unsupportedInputs = listOf("log(xyz)", "आज मौसम बहुत अच्छा है")
        for (bad in unsupportedInputs) {
            val sol = SmartMathEngine.solve(bad, "hi")
            assertTrue("Unsupported input '$bad' must trigger honest fallback", SmartMathEngine.isOfflineLimited(sol))
        }
    }

    // 7. Automated Play Store Disclosure, Manifest & CI Consistency Guard
    @Test
    fun test07_playStoreDisclosureAndManifestConsistencyGuard() {
        val root = findRepoRoot() ?: return

        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val internetLines = manifest.lines().filter { it.contains("android.permission.INTERNET") }
        assertTrue(
            "Source manifest must only reference INTERNET with tools:node=\"remove\"",
            internetLines.all { it.contains("""tools:node="remove"""") }
        )
        val netStateLines = manifest.lines().filter { it.contains("android.permission.ACCESS_NETWORK_STATE") }
        assertTrue(
            "Source manifest must only reference ACCESS_NETWORK_STATE with tools:node=\"remove\"",
            netStateLines.all { it.contains("""tools:node="remove"""") }
        )
        assertFalse("Manifest must not declare MEDIA_PROJECTION", manifest.contains("FOREGROUND_SERVICE_MEDIA_PROJECTION"))
        assertTrue("Manifest must enforce allowBackup=false", manifest.contains("""android:allowBackup="false""""))

        listOf(
            "app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml",
            "app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
        ).forEach { relPath ->
            val mergedFile = File(root, relPath)
            if (mergedFile.exists()) {
                val merged = mergedFile.readText()
                assertFalse("Merged manifest $relPath must not contain INTERNET", merged.contains("android.permission.INTERNET"))
                assertFalse("Merged manifest $relPath must not contain ACCESS_NETWORK_STATE", merged.contains("android.permission.ACCESS_NETWORK_STATE"))
                assertFalse("Merged manifest $relPath must not contain datatransport components", merged.contains("com.google.android.datatransport"))
            }
        }

        val accDisclosure = File(root, "backend/accessibility-disclosure.html").readText()
        val privacyPolicy = File(root, "backend/privacy-policy.html").readText()
        assertFalse("accessibility-disclosure.html must not claim ACTION_SET_TEXT", accDisclosure.contains("ACTION_SET_TEXT"))
        assertFalse("privacy-policy.html must not claim ACTION_SET_TEXT", privacyPolicy.contains("ACTION_SET_TEXT"))
        assertFalse("accessibility-disclosure.html must not claim 1-Tap AutoFill", accDisclosure.contains("1-Tap AutoFill"))
        assertFalse("privacy-policy.html must not claim AutoFill answers", privacyPolicy.contains("AutoFill answers"))

        val releaseWorkflow = File(root, ".github/workflows/release.yml").readText()
        assertFalse("release.yml must not hardcode Gradle 9.9.3", releaseWorkflow.contains("9.9.3"))
        assertTrue("release.yml must invoke pinned ./gradlew", releaseWorkflow.contains("./gradlew"))
    }
}
