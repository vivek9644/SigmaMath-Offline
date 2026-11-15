package com.sigmamath.solver.lens

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.sigmamath.solver.core.util.Logger
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Hi-Translate & Circle-to-Search style Hybrid Accessibility & Vision Service.
 * - Level 1: Inspects Accessibility View Hierarchy text nodes with AST/Heuristic filtering.
 * - Level 2: On-Device ML Kit OCR via Accessibility takeScreenshot API (Android 11+) with zero-permission dialogs for Canvas/PDFs/Images.
 * - Zero memory leaks with depth limiting, safe bitmap recycling, and auto-evicting LRU cache.
 */
open class SmartLensAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SmartLensAccessibility"
        var instance: SmartLensAccessibilityService? = null
            private set
        var latestDetectedMath: String? = null
            private set

        // Advanced Math Recognition Patterns
        private val DATE_PATTERN = Pattern.compile("""\b\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}\b""")
        private val TIME_PATTERN = Pattern.compile("""\b\d{1,2}:\d{2}(:\d{2})?\s*(am|pm|AM|PM)?\b""")
        private val PHONE_PATTERN = Pattern.compile("""(\+?\d{1,3}[-.\s]?)?(\(?\d{3}\)?[-.\s]?)?\d{3}[-.\s]?\d{4}""")
        private val IP_PATTERN = Pattern.compile("""\b\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}\b""")
        private val SIMPLE_NUMBERING = Pattern.compile("""^\s*(\d{1,2}|[a-zA-Z])[\.\)\-]\s*$""")

        // Math Operator & Structure Patterns
        private val MATH_OPERATOR_PATTERN = Pattern.compile("""[\+\-\*\/×÷=\^√π∫%±≈≠≤≥∑∂∆]|d\/dx|lim|sin|cos|tan|log|ln|det\(""")
        private val EQUATION_STRUCTURE_PATTERN = Pattern.compile("""[-+]?([0-9a-zA-Z\(\)\.\s]+)\s*(=|<|>|≤|≥|≈)\s*([0-9a-zA-Z\(\)\.\s]+)""")
        private val ARITHMETIC_EXPRESSION_PATTERN = Pattern.compile("""[-+]?\(?[-+]?\d+(\.\d+)?\)?\s*[\+\-\*\/×÷\^]\s*\(?[-+]?\d+(\.\d+)?\)?""")
    }

    private val textCache = object : LinkedHashMap<String, Long>(
        16, 0.75f, true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > 100 || (System.currentTimeMillis() - (eldest?.value ?: 0L)) > 
                TimeUnit.MINUTES.toMillis(5)
        }
    }

    @Volatile
    private var currentForegroundPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Logger.i("SmartLensAccessibilityService connected and active", TAG)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let {
            handleAccessibilityEvent(it)
        }
    }

    private fun handleAccessibilityEvent(event: AccessibilityEvent) {
        try {
            val pkg = event.packageName?.toString()
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !pkg.isNullOrBlank()) {
                currentForegroundPackage = pkg
            }
            val effectivePkg = pkg ?: currentForegroundPackage
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(effectivePkg)) {
                FloatingSmartLensService.setOverlayHiddenBySensitiveApp(true)
                return
            } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !pkg.isNullOrBlank()) {
                FloatingSmartLensService.setOverlayHiddenBySensitiveApp(false)
            }

            val raw = event.text?.joinToString(" ") ?: ""
            val text = raw.take(500).trim()
            if (text.isNotEmpty()) {
                synchronized(textCache) {
                    textCache[text] = System.currentTimeMillis()
                }
                if (InputIntelligenceManager.SensitiveClipboardFilter.isSafeMathExpression(text) && isLikelyMathExpression(text)) {
                    latestDetectedMath = cleanMathString(text)
                }
            }
        } catch (e: Exception) {
            Logger.e("Error processing accessibility event", e, TAG)
        }
    }

    /**
     * Identifies the focused or nearest editable node in the active window hierarchy
     * and sets the final computed answer via ACTION_SET_TEXT.
     */
    fun autoFillAnswer(answer: String): Boolean {
        if (isActiveWindowSensitive()) return false
        val roots = getActiveRoots()
        if (roots.isEmpty()) return false
        try {
            val args = android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, answer)
            }

            // 1. Try currently focused input node
            for (root in roots) {
                val focusedNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                if (focusedNode != null) {
                    try {
                        if (focusedNode.isEditable && !focusedNode.isPassword &&
                            !InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(focusedNode.packageName?.toString())
                        ) {
                            val performed = focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                            if (performed) {
                                Logger.i("AutoFill successful on focused node", TAG)
                                return true
                            }
                        }
                    } finally {
                        try { focusedNode.recycle() } catch (_: Exception) {}
                    }
                }
            }

            // 2. Try first editable node in the tree hierarchy
            for (root in roots) {
                val editableNode = findFirstEditableNode(root, 0, 25)
                if (editableNode != null) {
                    try {
                        val performed = editableNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                        if (performed) {
                            Logger.i("AutoFill successful on nearest editable node", TAG)
                            return true
                        }
                    } finally {
                        try { editableNode.recycle() } catch (_: Exception) {}
                    }
                }
            }
        } catch (e: Exception) {
            Logger.e("Error performing autoFillAnswer", e, TAG)
        } finally {
            roots.forEach {
                try { it.recycle() } catch (_: Exception) {}
            }
        }
        return false
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?, depth: Int, maxDepth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > maxDepth) return null
        if (node.isPassword || InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(node.packageName?.toString())) {
            return null
        }
        try {
            if (node.isEditable && node.isVisibleToUser) {
                return node
            }
            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i) ?: continue
                val editable = findFirstEditableNode(child, depth + 1, maxDepth)
                if (editable != null) {
                    return editable
                } else {
                    try { child.recycle() } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            Logger.e("Error searching editable node", e, TAG)
        }
        return null
    }

    data class ScanResult(
        val detectedText: String,
        val targetX: Int,
        val targetY: Int,
        val bounds: Rect
    )

    private data class CandidateScoredNode(
        val text: String,
        val bounds: Rect,
        val score: Double
    )

    /**
     * Fast Real-Time Spatial Scoring Engine under hover lens coordinates (x, y).
     * Replaces naive early-returns with multi-candidate AST ranking:
     * Score = Containment + AreaTightness + MathDensity + LeafDepth + ClassBonus
     */
    fun scanTextNearPoint(x: Float, y: Float): ScanResult? {
        if (isActiveWindowSensitive()) return null
        val roots = getActiveRoots()
        if (roots.isEmpty()) return null
        val px = x.toInt()
        val py = y.toInt()

        val candidates = mutableListOf<CandidateScoredNode>()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 30) return
            if (node.isPassword) return
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(node.packageName?.toString())) return
            try {
                val rawText = if (node.isVisibleToUser) {
                    (node.text?.toString() ?: node.contentDescription?.toString())?.trim()
                } else {
                    null
                }
                if (!rawText.isNullOrBlank()) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        val inBounds = bounds.contains(px, py)
                        val centerX = bounds.centerX()
                        val centerY = bounds.centerY()
                        val dist = if (inBounds) 0.0 else Math.hypot((px - centerX).toDouble(), (py - centerY).toDouble())

                        if (inBounds || dist < 320.0) {
                            // 1. Containment score
                            val containmentWeight = if (inBounds) 100.0 else (40.0 - dist * 0.12).coerceAtLeast(0.0)

                            // 2. Area tightness: Smallest leaf container receives maximum points
                            val area = (bounds.width().toLong() * bounds.height().toLong()).coerceAtLeast(50L)
                            val areaWeight = 50.0 / Math.log10(area.toDouble() + 10.0)

                            // 3. Math density score: Ratio of math & numeric characters
                            val mathChars = rawText.count {
                                it.isDigit() || it in "+-*/=^√π∫%±≈≠≤≥∑∂∆×÷()[]{}xyzabcXYZABC"
                            }
                            val mathDensityWeight = (mathChars.toDouble() / rawText.length.coerceAtLeast(1)) * 35.0

                            // 4. Depth specificity bonus (leaf nodes are deeper in AST)
                            val depthBonus = (depth * 1.5).coerceAtMost(25.0)

                            // 5. Class affinity
                            val className = node.className?.toString() ?: ""
                            val classBonus = when {
                                className.contains("TextView", ignoreCase = true) || className.contains("EditText", ignoreCase = true) -> 20.0
                                className.contains("Math", ignoreCase = true) || className.contains("Formula", ignoreCase = true) -> 30.0
                                className.contains("ViewGroup", ignoreCase = true) || className.contains("Layout", ignoreCase = true) -> -25.0
                                else -> 0.0
                            }

                            val totalScore = containmentWeight + areaWeight + mathDensityWeight + depthBonus + classBonus
                            candidates.add(CandidateScoredNode(rawText, bounds, totalScore))
                        }
                    }
                }

                val count = node.childCount
                for (i in 0 until count) {
                    val child = node.getChild(i) ?: continue
                    try {
                        traverse(child, depth + 1)
                    } finally {
                        try { child.recycle() } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Logger.e("Error traversing node in scanTextNearPoint", e, TAG)
            }
        }

        try {
            for (root in roots) {
                traverse(root, 0)
            }
        } finally {
            roots.forEach {
                try { it.recycle() } catch (_: Exception) {}
            }
        }

        val bestCandidate = candidates.maxByOrNull { it.score }
        return if (bestCandidate != null && bestCandidate.text.isNotBlank()) {
            ScanResult(
                detectedText = bestCandidate.text,
                targetX = bestCandidate.bounds.centerX(),
                targetY = bestCandidate.bounds.centerY(),
                bounds = bestCandidate.bounds
            )
        } else null
    }

    override fun onInterrupt() {
        Logger.w("SmartLensAccessibilityService interrupted", TAG)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        resetSensitiveOverlayLock()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        resetSensitiveOverlayLock()
        synchronized(textCache) {
            textCache.clear()
        }
        latestDetectedMath = null
        if (instance == this) {
            instance = null
        }
        Logger.i("SmartLensAccessibilityService destroyed", TAG)
    }

    private fun resetSensitiveOverlayLock() {
        currentForegroundPackage = null
        if (FloatingSmartLensService.isHiddenBySensitiveApp) {
            FloatingSmartLensService.setOverlayHiddenBySensitiveApp(false)
        }
    }

    private fun isActiveWindowSensitive(): Boolean {
        val activePkg = currentForegroundPackage ?: rootInActiveWindow?.packageName?.toString()
        return InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(activePkg)
    }

    private fun getActiveRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { roots.add(it) }
        try {
            for (w in windows) {
                w.root?.let { r ->
                    if (!roots.contains(r)) roots.add(r)
                }
            }
        } catch (_: Exception) {}
        return roots
    }

    /**
     * Level 1: Extracts mathematical expressions from active screen window accessibility nodes.
     * Uses recursive node traversal with max depth and safe recycling.
     */
    fun extractMathEquationsFromScreen(): List<String> {
        val roots = getActiveRoots()
        if (roots.isEmpty()) return emptyList()
        val allTexts = mutableListOf<String>()

        try {
            for (root in roots) {
                try {
                    collectAllTextsSafe(root, allTexts, currentDepth = 0, maxDepth = 25)
                } catch (e: Exception) {
                    Logger.e("Error traversing accessibility nodes", e, TAG)
                }
            }
        } finally {
            roots.forEach {
                try { it.recycle() } catch (_: Exception) {}
            }
        }

        // Filter and score candidate math lines
        val candidates = mutableListOf<String>()
        for (raw in allTexts) {
            val trimmed = raw.trim()
            if (isLikelyMathExpression(trimmed)) {
                candidates.add(cleanMathString(trimmed))
            }
        }
        return candidates.distinct()
    }

    /**
     * Level 1: Extracts text from the specific node located at or closest to the given screen coordinates.
     * Used by the Drag-and-Aim Target Lens.
     */
    fun extractTextAtPosition(screenX: Int, screenY: Int): String? {
        if (isActiveWindowSensitive()) return null
        val roots = getActiveRoots()
        if (roots.isEmpty()) return null
        val candidates = mutableListOf<CandidateScoredNode>()

        fun searchNode(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 25) return
            // CRITICAL PRIVACY & PLAY STORE POLICY: Never inspect or extract password fields or sensitive apps (H7)
            if (node.isPassword) return
            val packageName = node.packageName?.toString()
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(packageName)) return
            try {
                val nodeText = (node.text?.toString() ?: node.contentDescription?.toString())?.trim()
                if (!nodeText.isNullOrBlank()) {
                    val bounds = Rect()
                    node.getBoundsInScreen(bounds)
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        val inBounds = bounds.contains(screenX, screenY)
                        val dist = if (inBounds) 0.0 else Math.hypot((bounds.centerX() - screenX).toDouble(), (bounds.centerY() - screenY).toDouble())
                        if (inBounds || dist < 350.0) {
                            val containmentWeight = if (inBounds) 100.0 else (40.0 - dist * 0.12).coerceAtLeast(0.0)
                            val area = (bounds.width().toLong() * bounds.height().toLong()).coerceAtLeast(50L)
                            val areaWeight = 50.0 / Math.log10(area.toDouble() + 10.0)
                            val mathChars = nodeText.count { it.isDigit() || it in "+-*/=^√π∫%±≈≠≤≥∑∂∆×÷()[]{}xyzabcXYZABC" }
                            val mathDensityWeight = (mathChars.toDouble() / nodeText.length.coerceAtLeast(1)) * 35.0
                            val depthBonus = (depth * 1.5).coerceAtMost(25.0)
                            val className = node.className?.toString() ?: ""
                            val classBonus = when {
                                className.contains("TextView", ignoreCase = true) || className.contains("EditText", ignoreCase = true) -> 20.0
                                className.contains("Math", ignoreCase = true) -> 30.0
                                className.contains("ViewGroup", ignoreCase = true) || className.contains("Layout", ignoreCase = true) -> -25.0
                                else -> 0.0
                            }
                            val score = containmentWeight + areaWeight + mathDensityWeight + depthBonus + classBonus
                            candidates.add(CandidateScoredNode(nodeText, bounds, score))
                        }
                    }
                }

                val childCount = node.childCount
                for (i in 0 until childCount) {
                    val child = node.getChild(i)
                    if (child != null) {
                        try {
                            searchNode(child, depth + 1)
                        } finally {
                            try { child.recycle() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Exception) {
                Logger.e("Error searching node at position", e, TAG)
            }
        }

        try {
            for (root in roots) {
                try {
                    searchNode(root, 0)
                } catch (e: Exception) {
                    Logger.e("Error in searchNode traversal", e, TAG)
                }
            }
        } finally {
            roots.forEach {
                try { it.recycle() } catch (_: Exception) {}
            }
        }

        val bestCandidate = candidates.maxByOrNull { it.score }
        return bestCandidate?.text?.let { cleanMathString(it) }
    }

    /**
     * Level 2: Captures a zero-permission screenshot using Accessibility API (Android 11+ / API 30+)
     */
    fun captureScreenBitmap(onResult: (Bitmap?) -> Unit) {
        if (isActiveWindowSensitive()) {
            onResult(null)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val executor = ContextCompat.getMainExecutor(applicationContext)
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    executor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshotResult: ScreenshotResult) {
                            try {
                                val hardwareBuffer = screenshotResult.hardwareBuffer
                                val colorSpace = screenshotResult.colorSpace
                                val bitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                    ?.copy(Bitmap.Config.ARGB_8888, false)
                                hardwareBuffer.close()
                                onResult(bitmap)
                            } catch (e: Exception) {
                                Logger.e("Error converting HardwareBuffer to Bitmap", e, TAG)
                                onResult(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Logger.w("takeScreenshot callback failed with code: $errorCode", TAG)
                            onResult(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Logger.e("Error invoking takeScreenshot", e, TAG)
                onResult(null)
            }
        } else {
            // Android 10 and below does not have Accessibility takeScreenshot
            onResult(null)
        }
    }

    /**
     * Level 2: Target Area OCR for Drag-and-Aim Lens.
     * Takes screenshot, crops the target area under the crosshair (X, Y), optimizes contrast for small characters,
     * and runs On-Device ML Kit OCR.
     */
    fun extractMathWithOcrAtPosition(
        screenX: Int,
        screenY: Int,
        boxWidthPx: Int,
        boxHeightPx: Int,
        onBitmapCaptured: (() -> Unit)? = null,
        onResult: (detectedMath: String?, croppedBitmap: Bitmap?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            captureScreenBitmap { fullBitmap ->
                onBitmapCaptured?.invoke()
                if (fullBitmap == null) {
                    val fallbackText = extractTextAtPosition(screenX, screenY)
                    onResult(fallbackText, null)
                    return@captureScreenBitmap
                }

                try {
                    val cropLeft = (screenX - boxWidthPx / 2).coerceIn(0, (fullBitmap.width - 1).coerceAtLeast(0))
                    val cropTop = (screenY - boxHeightPx / 2).coerceIn(0, (fullBitmap.height - 1).coerceAtLeast(0))
                    val cropWidth = boxWidthPx.coerceIn(1, (fullBitmap.width - cropLeft).coerceAtLeast(1))
                    val cropHeight = boxHeightPx.coerceIn(1, (fullBitmap.height - cropTop).coerceAtLeast(1))

                    val rawCropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                    try { fullBitmap.recycle() } catch (_: Exception) {}

                    // Preprocess small font/canvas text: 1.5x upscaling if height is small + high contrast
                    val processedBitmap = preprocessOcrBitmap(rawCropped)

                    val inputImage = InputImage.fromBitmap(processedBitmap, 0)
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    recognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            try {
                                var bestMath: String? = null
                                val allLines = mutableListOf<String>()

                                for (block in visionText.textBlocks) {
                                    for (line in block.lines) {
                                        val lineText = line.text.trim()
                                        if (lineText.isNotBlank()) {
                                            allLines.add(lineText)
                                            if (isLikelyMathExpression(lineText)) {
                                                bestMath = cleanMathString(lineText)
                                                break
                                            }
                                        }
                                    }
                                    if (bestMath != null) break
                                }

                                if (bestMath == null && allLines.isNotEmpty()) {
                                    val combined = allLines.joinToString(" ")
                                    if (isLikelyMathExpression(combined) || combined.any { it in "+-*=^/×÷√π∫" }) {
                                        bestMath = cleanMathString(combined)
                                    } else {
                                        bestMath = cleanMathString(allLines.first())
                                    }
                                }

                                onResult(bestMath, rawCropped)
                            } finally {
                                if (processedBitmap !== rawCropped && !processedBitmap.isRecycled) {
                                    try { processedBitmap.recycle() } catch (_: Exception) {}
                                }
                                try { recognizer.close() } catch (_: Exception) {}
                            }
                        }
                        .addOnFailureListener { e ->
                            Logger.e("ML Kit Target OCR error", e, TAG)
                            if (processedBitmap !== rawCropped && !processedBitmap.isRecycled) {
                                try { processedBitmap.recycle() } catch (_: Exception) {}
                            }
                            try { recognizer.close() } catch (_: Exception) {}
                            onResult(null, rawCropped)
                        }
                } catch (e: Exception) {
                    Logger.e("Error in extractMathWithOcrAtPosition", e, TAG)
                    onResult(null, null)
                }
            }
        } else {
            val fallbackText = extractTextAtPosition(screenX, screenY)
            onResult(fallbackText, null)
        }
    }

    /**
     * Enhances bitmap for ML Kit OCR:
     * - Upscales small resolution crops to retain subscript, superscript, and fraction details
     * - Applies subtle contrast and color matrix optimization to eliminate background noise in WebViews & Canvas
     */
    private fun preprocessOcrBitmap(src: Bitmap): Bitmap {
        return try {
            val scaleFactor = if (src.width < 600 || src.height < 400) 1.5f else 1.0f
            val targetW = (src.width * scaleFactor).toInt()
            val targetH = (src.height * scaleFactor).toInt()

            val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(output)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

            // High-contrast color filter to clearly separate equation glyphs from colored backgrounds
            val cm = android.graphics.ColorMatrix(
                floatArrayOf(
                    1.25f, 0f, 0f, 0f, -15f,
                    0f, 1.25f, 0f, 0f, -15f,
                    0f, 0f, 1.25f, 0f, -15f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            paint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)

            val destRect = android.graphics.Rect(0, 0, targetW, targetH)
            val srcRect = android.graphics.Rect(0, 0, src.width, src.height)
            canvas.drawBitmap(src, srcRect, destRect, paint)
            output
        } catch (_: Exception) {
            src
        }
    }

    /**
     * Level 2: Full-Screen OCR for Scan Screen Button.
     * Takes screenshot and runs On-Device ML Kit OCR on the entire screen.
     */
    fun extractMathWithOcrFullScreen(
        onResult: (equations: List<String>, fullBitmap: Bitmap?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            captureScreenBitmap { fullBitmap ->
                if (fullBitmap == null) {
                    onResult(emptyList(), null)
                    return@captureScreenBitmap
                }

                try {
                    val inputImage = InputImage.fromBitmap(fullBitmap, 0)
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    recognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            try {
                                val detectedMathLines = mutableListOf<String>()
                                for (block in visionText.textBlocks) {
                                    for (line in block.lines) {
                                        val text = line.text.trim()
                                        if (isLikelyMathExpression(text)) {
                                            detectedMathLines.add(cleanMathString(text))
                                        }
                                    }
                                }
                                onResult(detectedMathLines.distinct(), fullBitmap)
                            } finally {
                                try { recognizer.close() } catch (_: Exception) {}
                            }
                        }
                        .addOnFailureListener { e ->
                            Logger.e("ML Kit Fullscreen OCR error", e, TAG)
                            try { recognizer.close() } catch (_: Exception) {}
                            onResult(emptyList(), fullBitmap)
                        }
                } catch (e: Exception) {
                    Logger.e("Error processing full screen OCR", e, TAG)
                    onResult(emptyList(), fullBitmap)
                }
            }
        } else {
            onResult(emptyList(), null)
        }
    }

    /**
     * Traverses the node hierarchy safely with depth limiter to prevent stack overflow and memory leaks.
     */
    private fun collectAllTextsSafe(
        node: AccessibilityNodeInfo?,
        list: MutableList<String>,
        currentDepth: Int,
        maxDepth: Int
    ) {
        if (node == null || currentDepth > maxDepth || list.size > 200) return
        // CRITICAL PRIVACY & PLAY STORE POLICY: Never inspect or extract password fields or sensitive apps (H7)
        if (node.isPassword) return
        val packageName = node.packageName?.toString()
        if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(packageName)) return

        try {
            val text = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()
            if (!text.isNullOrBlank() && node.isVisibleToUser) {
                list.add(text)
            } else if (!desc.isNullOrBlank() && node.isVisibleToUser) {
                list.add(desc)
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    try {
                        collectAllTextsSafe(child, list, currentDepth + 1, maxDepth)
                    } finally {
                        try { child.recycle() } catch (_: Exception) {}
                    }
                }
            }
        } catch (e: Exception) {
            Logger.e("Error in collectAllTextsSafe", e, TAG)
        }
    }

    /**
     * Identifies if a string is a mathematical expression while filtering out false positives
     * (dates, phone numbers, timestamps, single list bullet numbers, etc.).
     */
    fun isLikelyMathExpression(text: String): Boolean {
        return EquationNormalizer.isLikelyMathExpression(text)
    }

    fun cleanMathString(raw: String): String {
        return EquationNormalizer.normalize(raw)
    }
}


