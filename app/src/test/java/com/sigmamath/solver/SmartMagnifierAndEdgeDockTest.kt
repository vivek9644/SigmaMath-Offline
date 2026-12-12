package com.sigmamath.solver

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.lens.ContextAwareTextDetector
import com.sigmamath.solver.lens.EdgeDockHandleView
import com.sigmamath.solver.lens.FloatingDragHudTooltipView
import com.sigmamath.solver.lens.FloatingMiniAnswerPillView
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.lens.HoverLensView
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.LensGestureController
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.lens.TextBoundingBlock
import com.sigmamath.solver.lens.TextRecognitionScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * Comprehensive 14-case Robolectric Verification Suite for the Hi Translate-Style
 * Smart Magnifier Mode & Smart Edge Docking Upgrade.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartMagnifierAndEdgeDockTest {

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

    private class RecordingCallbacks : LensGestureController.Callbacks {
        var clickCount = 0
        var longPressCount = 0
        var dragStartedCount = 0
        val dragMovePoints = mutableListOf<Pair<Float, Float>>()
        val hoverTransitions = mutableListOf<Boolean>()
        var lastDrop: QuadDrop? = null
        val dockTransitions = mutableListOf<Pair<Boolean, EdgeDockHandleView.DockEdge>>()
        var restoreFromDockCount = 0

        data class QuadDrop(val dropX: Int, val dropY: Int, val bubbleX: Int, val bubbleY: Int)

        override fun onBubbleClicked() { clickCount++ }
        override fun onBubbleLongPressed() { longPressCount++ }
        override fun onBubbleDragStarted() { dragStartedCount++ }
        override fun onBubbleDragMoved(rawX: Float, rawY: Float) { dragMovePoints.add(rawX to rawY) }
        override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {
            lastDrop = QuadDrop(dropX, dropY, bubbleX, bubbleY)
        }
        override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {
            hoverTransitions.add(isHover)
        }
        override fun onEdgeDockVisualChanged(
            isDocked: Boolean,
            edge: EdgeDockHandleView.DockEdge,
            newWidthPx: Int,
            newHeightPx: Int
        ) {
            dockTransitions.add(isDocked to edge)
        }
        override fun onBubbleRestoredFromDock() { restoreFromDockCount++ }
    }

    // 1. सामान्य Bubble Single Tap
    @Test
    fun test01_normalBubbleSingleTap_triggersClickWithoutDragOrDock() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 120f, 400f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 122f, 401f) // within touchSlop
        dispatchTouch(bubble, MotionEvent.ACTION_UP, 122f, 401f)

        assertEquals(1, cb.clickCount)
        assertEquals(0, cb.dragStartedCount)
        assertEquals(0, cb.longPressCount)
        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
    }

    // 2. सामान्य Bubble Drag
    @Test
    fun test02_normalBubbleDrag_movesSmoothlyWithoutTapOrLongPressConflict() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 100f, 500f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 240f, 520f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 340f, 540f)
        dispatchTouch(bubble, MotionEvent.ACTION_UP, 340f, 540f)

        assertEquals(0, cb.clickCount)
        assertEquals(0, cb.longPressCount)
        assertEquals(1, cb.dragStartedCount)
        assertEquals(2, cb.dragMovePoints.size)
        assertNotNull(cb.lastDrop)
    }

    // 3. Drag करते समय Magnifier Activation
    @Test
    fun test03_dragActivatesMagnifierAndRevertsCleanlyOnRelease() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 120f, 500f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 280f, 500f)
        assertTrue(controller.isDragging)
        assertEquals(listOf(true), cb.hoverTransitions)

        dispatchTouch(bubble, MotionEvent.ACTION_UP, 280f, 500f)
        assertFalse(controller.isDragging)
        assertEquals(listOf(true, false), cb.hoverTransitions)
    }

    // 4. Finger के ऊपर Magnifier Position
    @Test
    fun test04_magnifierStaysAboveFingerAndFlipsNearTopBoundary() {
        val lensPx = windowManager.dpToPx(72f)
        val midX = windowManager.screenWidth / 2f
        val midY = windowManager.screenHeight / 2f

        val midPos = windowManager.computeMagnifierPosition(midX, midY, lensPx)
        assertFalse("Mid-screen magnifier must stay above finger", midPos.isFlippedBelow)
        assertTrue(
            "Aim center (${midPos.aimCenterY}) must sit clearly above finger (${midY.toInt()})",
            midPos.aimCenterY < midY.toInt() - windowManager.dpToPx(40f)
        )
        assertTrue(midPos.windowX >= windowManager.cutoutInsetLeft)
        assertTrue(midPos.windowX + lensPx <= windowManager.screenWidth - windowManager.cutoutInsetRight)

        // Finger pushed to top edge / status bar -> must flip cleanly below finger without clipping
        val topY = (windowManager.cutoutInsetTop + windowManager.dpToPx(12f)).toFloat()
        val topPos = windowManager.computeMagnifierPosition(midX, topY, lensPx)
        assertTrue("Top-edge magnifier must flip below finger", topPos.isFlippedBelow)
        assertTrue(topPos.windowY >= windowManager.cutoutInsetTop)
        assertTrue(topPos.aimCenterY > topY.toInt())

        // Verify live drag passes the LIFTED aimCenterY (not raw occluded finger Y) to callbacks
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, midX, midY)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, midX + 50f, midY)
        val reportedAimY = cb.dragMovePoints.last().second
        assertTrue("Reported scan Y ($reportedAimY) must be lifted above finger Y ($midY)", reportedAimY < midY - 20f)
    }

    // 5. Single Word Recognition
    @Test
    fun test05_singleWordRecognition_detectsIsolatedWord() {
        val blocks = listOf(
            TextBoundingBlock("Photosynthesis", Rect(100, 300, 380, 360), depth = 5, className = "android.widget.TextView"),
            TextBoundingBlock("Unrelated footer button", Rect(100, 900, 500, 960), depth = 5, className = "android.widget.Button")
        )
        val result = ContextAwareTextDetector.detectContextAtPoint(200, 330, blocks)
        assertNotNull(result)
        assertEquals("Photosynthesis", result!!.text)
        assertEquals(TextRecognitionScope.WORD, result.scope)
        assertFalse(result.isMath)
    }

    // 6. Complete Sentence Recognition
    @Test
    fun test06_completeSentenceRecognition_assemblesSentenceAcrossFragmentsAndHindi() {
        // Horizontal fragments forming one complete English sentence in reading order
        val englishFragments = listOf(
            TextBoundingBlock("The quick brown fox", Rect(80, 400, 360, 445), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("jumps over the lazy dog.", Rect(370, 402, 720, 446), depth = 6, className = "android.widget.TextView")
        )
        val engRes = ContextAwareTextDetector.detectContextAtPoint(180, 420, englishFragments)
        assertNotNull(engRes)
        assertEquals("The quick brown fox jumps over the lazy dog.", engRes!!.text)
        assertEquals(TextRecognitionScope.SENTENCE, engRes.scope)

        // Hindi sentence with Devanagari Danda (।)
        val hindiBlocks = listOf(
            TextBoundingBlock("प्रकाश संश्लेषण पौधों में भोजन बनाने की प्रक्रिया है।", Rect(60, 500, 860, 550), depth = 5, className = "android.widget.TextView")
        )
        val hiRes = ContextAwareTextDetector.detectContextAtPoint(300, 520, hindiBlocks)
        assertNotNull(hiRes)
        assertEquals(TextRecognitionScope.SENTENCE, hiRes!!.scope)
        assertTrue(hiRes.text.contains("प्रकाश संश्लेषण"))
    }

    // 7. Complete Paragraph Recognition
    @Test
    fun test07_completeParagraphRecognition_mergesReadingOrderLinesWithoutBleedingNextParagraph() {
        val blocks = listOf(
            // Paragraph 1 (3 adjacent lines, ~12px vertical gaps)
            TextBoundingBlock("Photosynthesis converts light energy into fuel.", Rect(60, 200, 820, 244), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("Plants absorb sunlight through green chlorophyll.", Rect(60, 256, 810, 300), depth = 6, className = "android.widget.TextView"),
            TextBoundingBlock("Oxygen is released back into the atmosphere.", Rect(60, 312, 790, 356), depth = 6, className = "android.widget.TextView"),
            // Paragraph 2 separated by a large 120px paragraph break
            TextBoundingBlock("Respiration breaks down glucose inside cells.", Rect(60, 476, 800, 520), depth = 6, className = "android.widget.TextView")
        )
        val result = ContextAwareTextDetector.detectContextAtPoint(250, 275, blocks)
        assertNotNull(result)
        assertEquals(TextRecognitionScope.PARAGRAPH, result!!.scope)
        assertEquals(3, result.lineCount)
        assertTrue(result.text.startsWith("Photosynthesis converts light energy"))
        assertTrue(result.text.contains("Plants absorb sunlight"))
        assertTrue(result.text.endsWith("back into the atmosphere."))
        assertFalse("Must NOT bleed into separated second paragraph", result.text.contains("Respiration"))
    }

    // 8. Drag Release के बाद Edge Docking & Pill Auto-Hide / Restore
    @Test
    fun test08_postDragEdgeDockingAndPillAutoHideRestore_lifecycle() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        // When Answer/Text Pill opens -> Bubble hides immediately
        controller.hideBubbleForPill(bubble)
        assertTrue(controller.isHiddenForPill)
        assertEquals(View.GONE, bubble.visibility)

        // When Pill closes -> Bubble restores to IDLE_VISIBLE
        controller.restoreBubbleAfterPill(bubble, params, isHubOpen = false)
        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
        assertEquals(View.VISIBLE, bubble.visibility)

        // After 3 seconds of idle -> automatically docks into Edge Arrow Handle
        shadowOf(Looper.getMainLooper()).idleFor(LensGestureController.AUTO_DOCK_IDLE_DELAY_MS + 100L, TimeUnit.MILLISECONDS)
        assertEquals(LensGestureController.BubbleVisualState.DOCKED_EDGE_ARROW, controller.currentState)
        assertTrue(controller.isDockedToEdge)
        assertTrue(cb.dockTransitions.any { it.first })
    }

    // 9. Arrow Handle Activation (Direct Drag from Arrow Handle -> Smart Magnifier)
    @Test
    fun test09_arrowHandleActivation_supportsDirectDragStraightToMagnifier() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        // Put bubble into docked Edge Arrow state
        controller.dockBubbleToEdgeArrow(bubble, params)
        assertEquals(LensGestureController.BubbleVisualState.DOCKED_EDGE_ARROW, controller.currentState)

        // Touch docked arrow and drag directly past touchSlop -> Magnifier activates immediately!
        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 18f, 450f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 240f, 450f)

        assertTrue("Direct drag from docked arrow must activate Magnifier", controller.isDragging)
        assertEquals(1, cb.dragStartedCount)
        assertEquals(listOf(true), cb.hoverTransitions)
        assertEquals(0, cb.clickCount)
    }

    // 10. Arrow से Bubble Restore (Single Tap on Arrow Handle)
    @Test
    fun test10_arrowHandleSingleTap_restoresBubbleToSafeBoundsAndEdgeDockViewRenders() {
        val cb = RecordingCallbacks()
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        controller.dockBubbleToEdgeArrow(bubble, params)
        assertEquals(LensGestureController.BubbleVisualState.DOCKED_EDGE_ARROW, controller.currentState)

        // Single tap on docked Edge Arrow -> restores full active bubble (does NOT misfire Hub click)
        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 18f, 450f)
        dispatchTouch(bubble, MotionEvent.ACTION_UP, 20f, 452f)

        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, controller.currentState)
        assertEquals(1, cb.restoreFromDockCount)
        assertEquals(0, cb.clickCount)
        assertTrue(params.x >= windowManager.safeRestingLeftX())

        // Verify EdgeDockHandleView draws cleanly for both LEFT and RIGHT edges without throwing
        val dockView = EdgeDockHandleView(context)
        dockView.layout(0, 0, windowManager.dockHandleTouchWidthPx(), windowManager.dockHandleHeightPx())
        dockView.dockEdge = EdgeDockHandleView.DockEdge.LEFT
        dockView.draw(Canvas())
        dockView.dockEdge = EdgeDockHandleView.DockEdge.RIGHT
        dockView.draw(Canvas())
    }

    // 11. Android Back Gesture Compatibility
    @Test
    fun test11_androidBackGestureCompatibility_strictlyBoundsExclusionRectAndLeavesEdgeFree() {
        val dockW = windowManager.dockHandleTouchWidthPx()
        val dockH = windowManager.dockHandleHeightPx()

        // Touch width must be >= 48dp for accessible tap activation
        assertTrue("Dock handle touch width must be >= 48dp", dockW >= windowManager.dpToPx(48f))
        // Vertical exclusion must stay compact (<= 72dp, far under Android's 200dp per-edge cap)
        val exclusion = windowManager.computeBoundedExclusionRect(dockW, dockH)
        assertTrue("Dock exclusion height must stay <= 72dp", exclusion.height() <= windowManager.dpToPx(72f))
        assertTrue("Dock exclusion must stay well under Android 200dp limit", exclusion.height() < windowManager.dpToPx(190f))

        // Even for oversized views, computeBoundedExclusionRect caps strictly at <= 190dp
        val capped = windowManager.computeBoundedExclusionRect(dockW, windowManager.dpToPx(500f))
        assertEquals(windowManager.dpToPx(190f), capped.height())
    }

    // 12. Existing Popup और अन्य Features (Math Answer Pill + Copy/Solve Card + HUD + HoverLens)
    @Test
    fun test12_existingPopupFeaturesAndCopySolveCard_preservedWithoutRegression() {
        var copiedText = ""
        var openedInSolver = ""
        val pill = FloatingMiniAnswerPillView(
            context = context,
            isHindi = true,
            onOpenSteps = { openedInSolver = it },
            onCopyAnswer = {},
            onCopyText = { copiedText = it },
            onDismiss = {}
        )

        // 1) Non-math sentence Copy/Solve card mode
        pill.setTextPreview("Energy cannot be created or destroyed.", TextRecognitionScope.SENTENCE)
        assertTrue(pill.isTextPreviewMode())
        assertTrue(pill.isFillButtonVisible())
        assertFalse(pill.isExplainButtonVisible())
        assertEquals("Energy cannot be created or destroyed.", pill.getCurrentEquation())

        // 2) Math solution mode still works identically
        pill.setSolution("2x + 5 = 15", "x = 5", isCalculating = false, isError = false)
        assertFalse(pill.isTextPreviewMode())
        assertTrue(pill.isFillButtonVisible())
        assertTrue(pill.isExplainButtonVisible())
        assertEquals("Σ", pill.getIconBadgeText())
        pill.cancelImmediate()

        // 3) Live Drag HUD shows scope chip & preview for Word/Sentence/Paragraph and Math
        val hud = FloatingDragHudTooltipView(context).apply { setLanguage(false) }
        hud.updateDetectedContext("Photosynthesis", TextRecognitionScope.WORD, null)
        assertEquals("Word", hud.getDisplayedScopeLabel())
        assertEquals("Photosynthesis", hud.getDisplayedPreviewText())

        hud.updateDetectedContext("2x + 5 = 15", TextRecognitionScope.MATH, "x = 5")
        assertEquals("Σ Math", hud.getDisplayedScopeLabel())
        assertTrue(hud.getDisplayedAnswerPreview().contains("x = 5"))
        hud.cancelImmediate()

        // 4) HoverLensView transitions cleanly across SEARCHING, TEXT_LOCKED, MATH_LOCKED
        val lens = HoverLensView(context)
        assertEquals(HoverLensView.LensLockState.SEARCHING, lens.getLockState())
        lens.setLockState(HoverLensView.LensLockState.TEXT_LOCKED)
        assertEquals(HoverLensView.LensLockState.TEXT_LOCKED, lens.getLockState())
        lens.setTargetLocked(true)
        assertEquals(HoverLensView.LensLockState.MATH_LOCKED, lens.getLockState())
        assertEquals("", copiedText)
        assertEquals("", openedInSolver)
    }

    // 13. App Background / Foreground Behaviour & Sensitive App Shield
    @Test
    fun test13_appBackgroundForegroundAndSensitiveAppBehaviour_detachesAndRestoresSafely() {
        assertTrue(InputIntelligenceManager.SensitiveAppManager.isSensitivePackage("com.phonepe.app"))
        assertTrue(InputIntelligenceManager.SensitiveAppManager.isSensitivePackage("com.sbi.lotusintouch"))
        assertFalse(InputIntelligenceManager.SensitiveAppManager.isSensitivePackage("com.android.chrome"))

        val controller = Robolectric.buildService(FloatingSmartLensService::class.java).create()
        val service = controller.get()
        FloatingSmartLensService.setOverlayHiddenBySensitiveApp(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(FloatingSmartLensService.isHiddenBySensitiveApp)

        FloatingSmartLensService.setOverlayHiddenBySensitiveApp(false)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(FloatingSmartLensService.isHiddenBySensitiveApp)

        service.handleForegroundAppChanged("com.android.chrome")
        shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
    }

    // 14. Memory और Service Lifecycle
    @Test
    fun test14_memoryAndServiceLifecycle_cancelsAllJobsAnimatorsAndDetachesCleanly() {
        val serviceController = Robolectric.buildService(FloatingSmartLensService::class.java).create()
        val service = serviceController.get()
        assertTrue(FloatingSmartLensService.isRunning)
        assertNotNull(FloatingSmartLensService.activeInstance)

        service.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        serviceController.destroy()

        assertFalse(FloatingSmartLensService.isRunning)
        assertEquals(null, FloatingSmartLensService.activeInstance)

        // Controller destroy cleanly cancels pending idle/long-press timers with no crash
        val cb = RecordingCallbacks()
        val gestureController = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        gestureController.startIdleTimer(bubble, params, isOverlayOpen = false)
        gestureController.destroy(bubble)
        shadowOf(Looper.getMainLooper()).idleFor(4000L, TimeUnit.MILLISECONDS)
        assertEquals(LensGestureController.BubbleVisualState.IDLE_VISIBLE, gestureController.currentState)
    }

    // 15. RecyclerView / Chat Bubble Boundary Separation (Stage 5)
    @Test
    fun test15_recyclerViewContainerGroupBoundary_preventsChatBubblesMerging() {
        val blocks = listOf(
            // Chat Message 1 (two wrapped lines inside same RecyclerView item containerGroupId = 1)
            TextBoundingBlock(
                "Hey, did you finish the chapter",
                Rect(80, 200, 720, 244),
                depth = 7,
                className = "android.widget.TextView",
                containerGroupId = 1
            ),
            TextBoundingBlock(
                "on quadratic equations today?",
                Rect(80, 250, 680, 294),
                depth = 7,
                className = "android.widget.TextView",
                containerGroupId = 1
            ),
            // Chat Message 2 (vertically close, but different RecyclerView item containerGroupId = 2)
            TextBoundingBlock(
                "Yes, I solved all exercises cleanly.",
                Rect(80, 306, 740, 350),
                depth = 7,
                className = "android.widget.TextView",
                containerGroupId = 2
            )
        )

        val firstMsg = ContextAwareTextDetector.detectContextAtPoint(200, 220, blocks)
        assertNotNull(firstMsg)
        assertTrue(firstMsg!!.text.contains("finish the chapter"))
        assertTrue(firstMsg.text.contains("quadratic equations today?"))
        assertFalse("Must NOT merge into next RecyclerView chat item", firstMsg.text.contains("solved all exercises"))

        val secondMsg = ContextAwareTextDetector.detectContextAtPoint(200, 325, blocks)
        assertNotNull(secondMsg)
        assertEquals("Yes, I solved all exercises cleanly.", secondMsg!!.text)
    }

    // 16. Devanagari Danda (। / ॥) Word Token Boundary Fix (Stage 5)
    @Test
    fun test16_devanagariDandaWithoutSpaces_splitsWordsAndClassifiesCorrectly() {
        assertEquals(
            TextRecognitionScope.SENTENCE,
            ContextAwareTextDetector.classifyScope("राम।श्याम", visualLineCount = 1)
        )
        assertEquals(
            TextRecognitionScope.WORD,
            ContextAwareTextDetector.classifyScope("समीकरण", visualLineCount = 1)
        )
    }

    // 17. Screen-Space Coordinate Alignment (FLAG_LAYOUT_IN_SCREEN) & Flipped-Below HUD (Stage 3)
    @Test
    fun test17_overlayWindowFlagsAndFlippedBelowHudPlacement_alignedToScreenSpace() {
        val bubbleParams = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        val pillParams = windowManager.createPillLayoutParams(bubbleParams.x, bubbleParams.y, isLeftEdge = true)
        val normalHudParams = windowManager.createHudLayoutParams(540, 600, isFlippedBelow = false)
        val flippedHudParams = windowManager.createHudLayoutParams(540, 240, isFlippedBelow = true)

        listOf(bubbleParams, pillParams, normalHudParams, flippedHudParams).forEach { lp ->
            assertTrue(
                "Overlay must use FLAG_LAYOUT_IN_SCREEN for raw-screen coordinate alignment",
                (lp.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN) != 0
            )
            assertEquals(
                "Overlay must NEVER use FLAG_LAYOUT_NO_LIMITS",
                0,
                lp.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
        }

        assertTrue("Normal mid-screen HUD should sit above magnifier", normalHudParams.y < 600)
        assertTrue("Flipped-below HUD should sit below magnifier", flippedHudParams.y > 240)
    }

    // 18. Sensitive Content Filter Guard Across Math & Non-Math Preview Pills (Stage 1)
    @Test
    fun test18_sensitiveContentFilter_blocksOtpPasswordCardWhileAllowingMathAndProse() {
        assertTrue(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("123456"))
        assertTrue(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("Your OTP is 849201"))
        assertTrue(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("4532 1234 5678 9012"))
        assertTrue(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("password: mysecret"))

        assertFalse(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("2x + 5 = 15"))
        assertFalse(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("Photosynthesis converts sunlight into energy."))
        assertFalse(InputIntelligenceManager.SensitiveClipboardFilter.isSensitiveContent("प्रकाश संश्लेषण पौधों की प्रक्रिया है।"))
    }

    // 19. Single Auto-Dismiss Callback & Resting Edge Position Preservation (Stage 1 & Stage 3)
    @Test
    fun test19_autoDismissSingleCallbackAndRestingEdgeNotOverwrittenOnDrop() {
        var dismissCount = 0
        val pill = FloatingMiniAnswerPillView(
            context = context,
            isHindi = false,
            onOpenSteps = {},
            onCopyAnswer = {},
            onCopyText = {},
            onDismiss = { dismissCount++ }
        )
        pill.setSolution("2x = 10", "x = 5", isCalculating = false, isError = false)
        shadowOf(Looper.getMainLooper()).idleFor(15_000L, TimeUnit.MILLISECONDS)
        assertEquals("Auto-dismiss must notify owner callback cleanly once", 1, dismissCount)
        pill.cancelImmediate()

        // Verify drop callback's saved resting edge X is NOT overwritten by mid-screen drop coordinates
        val expectedEdgeX = windowManager.safeRestingLeftX()
        val cb = object : LensGestureController.Callbacks {
            override fun onBubbleClicked() {}
            override fun onBubbleLongPressed() {}
            override fun onBubbleDragStarted() {}
            override fun onBubbleDragMoved(rawX: Float, rawY: Float) {}
            override fun onBubbleDropped(dropX: Int, dropY: Int, bubbleX: Int, bubbleY: Int) {
                windowManager.saveBubblePosition(expectedEdgeX, bubbleY)
            }
            override fun onTransformToHoverLens(isHover: Boolean, newSizePx: Int) {}
        }
        val controller = LensGestureController(context, windowManager, scope, cb)
        val bubble = FrameLayout(context)
        val params = windowManager.createBubbleLayoutParams(windowManager.dpToPx(56f))
        controller.attachTouchListener(bubble, params)

        dispatchTouch(bubble, MotionEvent.ACTION_DOWN, 120f, 500f)
        dispatchTouch(bubble, MotionEvent.ACTION_MOVE, 520f, 500f)
        dispatchTouch(bubble, MotionEvent.ACTION_UP, 520f, 500f)

        val saved = windowManager.getSavedBubblePosition()
        assertNotNull(saved)
        assertEquals("Saved resting edge X must not be overwritten by mid-screen drop X", expectedEdgeX, saved!!.first)
    }

    // 20. In-Place Preview HUD -> Answer Pill Morph Anchoring
    @Test
    fun test20_previewMorphAnchor_transformsInPlaceWithoutDroppingBelowQuestion() {
        val centerX = windowManager.screenWidth / 2
        val questionY = (windowManager.screenHeight * 0.72f).toInt()
        val hudParams = windowManager.createHudLayoutParams(centerX, questionY, isFlippedBelow = false)
        val hudHeightPx = windowManager.dpToPx(84f)
        val anchorAbove = OverlayWindowManager.PillMorphAnchor(
            hudX = hudParams.x,
            hudY = hudParams.y,
            hudWidth = hudParams.width,
            hudHeight = hudHeightPx,
            isFlippedBelow = false
        )

        val morphedParams = windowManager.createPillLayoutParamsForAnchor(anchorAbove)
        val estimatedPillHeight = windowManager.dpToPx(128f)
        assertTrue(
            "Morphed pill must remain above the question instead of spawning below it (pillBottom=${morphedParams.y + estimatedPillHeight}, questionY=$questionY)",
            morphedParams.y + estimatedPillHeight <= questionY
        )
        assertTrue(
            "Morphed pill bottom edge should align with the preview HUD bottom edge",
            kotlin.math.abs((morphedParams.y + estimatedPillHeight) - anchorAbove.bottomY) <= 2
        )
        assertTrue(
            "Morphed pill must stay within horizontal screen bounds",
            morphedParams.x >= windowManager.cutoutInsetLeft &&
                morphedParams.x + morphedParams.width <= windowManager.screenWidth - windowManager.cutoutInsetRight
        )

        // When preview was flipped below near the top bar, keep top edge aligned to anchor.hudY
        val topQuestionY = windowManager.cutoutInsetTop + windowManager.dpToPx(48f)
        val flippedHud = windowManager.createHudLayoutParams(centerX, topQuestionY, isFlippedBelow = true)
        val anchorBelow = OverlayWindowManager.PillMorphAnchor(
            hudX = flippedHud.x,
            hudY = flippedHud.y,
            hudWidth = flippedHud.width,
            hudHeight = hudHeightPx,
            isFlippedBelow = true
        )
        val flippedMorphed = windowManager.createPillLayoutParamsForAnchor(anchorBelow)
        assertEquals("Flipped-below morphed pill should anchor its top edge to the preview HUD", anchorBelow.hudY, flippedMorphed.y)

        // Morphed FloatingMiniAnswerPillView starts opaque (alpha == 1f) without fade-out/fade-in blink
        val morphedPill = FloatingMiniAnswerPillView(
            context = context,
            isHindi = true,
            onOpenSteps = {},
            onCopyAnswer = {},
            onExplain = {},
            onDismiss = {},
            morphFromPreview = true
        )
        assertEquals("Morphed pill must start opaque for seamless swap", 1f, morphedPill.alpha, 0.01f)
        morphedPill.setSolution("45 + 82", "127", isCalculating = false, isError = false)
        assertEquals("45 + 82", morphedPill.getCurrentEquation())
        assertTrue(morphedPill.isFillButtonVisible())
        assertTrue(morphedPill.isExplainButtonVisible())
        morphedPill.cancelImmediate()
    }
}

