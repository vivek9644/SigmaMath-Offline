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
import com.sigmamath.solver.core.util.Logger
import java.util.regex.Pattern

/**
 * Hybrid On-Demand Accessibility & Vision Service for Smart Lens.
 * - Level 1: Inspects Accessibility View Hierarchy text nodes strictly on-demand when user aims or scans.
 * - Level 2: On-Device ML Kit OCR via Accessibility takeScreenshot API (Android 11+) on explicit user trigger.
 * - Strictly zero passive background text caching or logging; automatically shields banking & password apps.
 */
open class SmartLensAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SmartLensAccessibility"
        const val SIGMA_OVERLAY_IGNORE_TAG = "SIGMA_OVERLAY_SELF_IGNORE"
        private val OWN_OVERLAY_TEXT_MARKERS = setOf(
            "Σ", "⚡", "‹", "›",
            "शब्द", "वाक्य", "पैराग्राफ़", "गणित",
            "Word", "Sentence", "Paragraph", "Math",
            "लक्ष्य खोज रहे हैं...", "Scanning target...",
            "🔍 सवाल पर ले जाएँ • छोड़ने पर OCR", "🔍 Aim at math • Release for OCR",
            "सवाल पर ले जाएँ • छोड़ने पर OCR", "Aim at math • Release for OCR",
            "सवाल पर रोकें या छोड़ें • लाइव OCR", "Hold steady or release • Live OCR",
            "टेक्स्ट या सवाल पर ले जाएँ", "Aim at text or math",
            "लाइव OCR स्कैन हो रहा है...", "Scanning Live OCR..."
        )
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

        private val SEARCH_OR_URL_TOKENS = listOf(
            "search", "url_bar", "omnibox", "address", "location_bar",
            "search_box", "search_src_text", "search_plate", "search_bar",
            "find_in_page", "query", "खोज", "खोजें", "सर्च", "web address", "type url"
        )
        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
            "org.mozilla.firefox", "com.sec.android.app.sbrowser",
            "com.microsoft.emmx", "com.opera.browser", "com.brave.browser",
            "com.duckduckgo.mobile.android"
        )
        private val ANSWER_FIELD_TOKENS = listOf(
            "answer", "ans", "result", "solution", "value", "input", "captcha",
            "reply", "message", "comment", "उत्तर", "जवाब", "मान"
        )

        /**
         * Pure testable guard that identifies search bars, browser URL/omnibox fields,
         * and top chrome filter inputs so Auto-Fill never dumps answers into the wrong box.
         */
        fun isSearchOrAddressField(
            viewIdResourceName: String?,
            hintText: String?,
            contentDescription: String?,
            currentText: String?,
            inputType: Int,
            topPx: Int,
            screenHeightPx: Int,
            packageName: String?,
            isExplicitlyFocused: Boolean = false
        ): Boolean {
            val idLower = viewIdResourceName?.lowercase().orEmpty()
            val hintLower = hintText?.lowercase().orEmpty()
            val descLower = contentDescription?.lowercase().orEmpty()
            val pkgLower = packageName?.lowercase().orEmpty()

            // Always block browser URL/address bars even if accidentally focused
            if (idLower.contains("url_bar") || idLower.contains("omnibox") || idLower.contains("location_bar")) {
                return true
            }
            if (isExplicitlyFocused) {
                return false
            }

            // When not explicitly focused, strictly reject any search/query/URL input
            val combinedMeta = "$idLower $hintLower $descLower"
            if (SEARCH_OR_URL_TOKENS.any { token -> combinedMeta.contains(token) }) {
                return true
            }

            val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
            if (variation == android.text.InputType.TYPE_TEXT_VARIATION_URI) {
                return true
            }

            // Reject top toolbar fields (top 14% of screen) in browsers/search apps when unfocused
            if (screenHeightPx > 0 && topPx < (screenHeightPx * 0.14f).toInt()) {
                val isBrowser = BROWSER_PACKAGES.any { pkgLower.contains(it) }
                val looksLikeUrl = currentText?.let { it.startsWith("http") || it.contains(".com") || it.contains(".org") } == true
                if (isBrowser || looksLikeUrl) {
                    return true
                }
            }
            return false
        }

        private fun isLikelyHeadingLine(line: String): Boolean {
            val t = line.trim()
            if (t.isBlank()) return true
            if (t in OWN_OVERLAY_TEXT_MARKERS) return true
            if (t.length <= 32 && !t.any { it in "=+-*/^√∫%?" } && !t.contains("।")) {
                val hasLetters = t.any { it.isLetter() || it in '\u0900'..'\u097F' }
                val hasNoMathCall = !Regex("""(?i)\b(det|inv|trace|transpose|sin|cos|tan|log|ln|lim|sum|nCr|nPr)\b""").containsMatchIn(t)
                if (hasLetters && hasNoMathCall && !EquationNormalizer.isLikelyMathExpression(t)) {
                    return true
                }
            }
            return false
        }

        /**
         * Pure testable OCR candidate selector for Drag-and-Aim & Area Snip crops:
         * 1. Rejects pure card titles / headings (`3×3 सारणिक`, `द्विघात विस्तार`, etc.).
         * 2. Merges multi-line Hindi/English word problems into a single complete question
         *    instead of chopping to Line 1.
         * 3. For symbolic crops, picks the best solvable math expression closest to the
         *    crop center (where the user actually aimed!).
         */
        fun selectBestOcrMathCandidate(rawOcrText: String): String? {
            val lines = rawOcrText.lines().map { it.trim() }.filter { it.isNotBlank() && it !in OWN_OVERLAY_TEXT_MARKERS }
            if (lines.isEmpty()) return null

            val nonHeadingLines = lines.filterNot { isLikelyHeadingLine(it) }
            if (nonHeadingLines.isEmpty()) return null

            // 1. Check if consecutive prose lines form a solvable multi-line Word Problem
            val proseLines = nonHeadingLines.filter { line ->
                val isPureSymbolic = line.contains("=") || line.contains("∫") ||
                        Regex("""(?i)\b(det|inv|trace|transpose|d/dx|log\d*|sin|cos|tan)\s*\(""").containsMatchIn(line)
                !isPureSymbolic
            }
            if (proseLines.size >= 2) {
                val mergedProse = EquationNormalizer.normalize(proseLines.joinToString(" "))
                if (com.sigmamath.solver.data.engine.WordProblemSolver.looksLikeWordProblem(mergedProse) &&
                    com.sigmamath.solver.data.engine.WordProblemSolver.canSolve(mergedProse)
                ) {
                    return mergedProse
                }
            }

            // 2. Score each non-heading candidate line (prefer solvable math closest to vertical center)
            val midIdx = (nonHeadingLines.size - 1) / 2.0
            var bestCandidate: String? = null
            var bestScore = Double.NEGATIVE_INFINITY

            for ((idx, line) in nonHeadingLines.withIndex()) {
                val norm = EquationNormalizer.normalize(line)
                val looksMath = EquationNormalizer.isLikelyMathExpression(line) ||
                        EquationNormalizer.isLikelyMathExpression(norm)
                if (!looksMath) continue

                var score = 0.0
                if (com.sigmamath.solver.data.engine.SmartMathEngine.canSolve(norm)) {
                    score += 100.0
                }
                // Center proximity (user aimed the bubble crosshair at the middle of the crop)
                score += (24.0 - kotlin.math.abs(idx - midIdx) * 8.0).coerceAtLeast(0.0)
                if (norm.contains("=") || norm.contains("∫") || norm.contains("^") ||
                    Regex("""(?i)\b(det|inv|trace|transpose|d/dx|log\d*|sin|cos|tan|sum|nCr|nPr)\b""").containsMatchIn(norm)
                ) {
                    score += 18.0
                }
                if (com.sigmamath.solver.data.engine.WordProblemSolver.canSolve(norm)) {
                    score += 15.0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestCandidate = norm
                }
            }

            if (bestCandidate != null) return bestCandidate

            // 3. Fallback: join remaining non-heading lines if combined form is valid math/word problem
            val mergedAll = EquationNormalizer.normalize(nonHeadingLines.joinToString(" "))
            return if (EquationNormalizer.isLikelyMathExpression(mergedAll) ||
                com.sigmamath.solver.data.engine.SmartMathEngine.canSolve(mergedAll)
            ) {
                mergedAll
            } else {
                null
            }
        }
    }

    private val ocrExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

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
            if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString()
            if (pkg.isNullOrBlank()) return

            // Ignore keyboards, notification shade, volume HUD, and SigmaMath's own overlay window transitions
            if (pkg == applicationContext.packageName ||
                InputIntelligenceManager.SensitiveAppManager.isTransientSystemPackage(pkg)
            ) {
                return
            }

            val previousPkg = currentForegroundPackage
            currentForegroundPackage = pkg

            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(pkg)) {
                latestDetectedMath = null
                FloatingSmartLensService.setOverlayHiddenBySensitiveApp(true)
                return
            }

            // Leaving a sensitive app -> safely restore bubble
            if (FloatingSmartLensService.isHiddenBySensitiveApp) {
                FloatingSmartLensService.setOverlayHiddenBySensitiveApp(false)
            }

            // Whenever the user switches to a different app, dismiss any open focusable Hub/Snip/Pill
            // so SigmaMath overlays never steal focus or block newly opened apps.
            if (previousPkg != null && previousPkg != pkg) {
                FloatingSmartLensService.onForegroundAppChanged(pkg)
            }
        } catch (e: Exception) {
            Logger.e("Error processing accessibility event", e, TAG)
        }
    }

    /**
     * Safely identifies the focused (or verified non-search answer) editable node in the active window
     * hierarchy and sets the computed answer via ACTION_SET_TEXT.
     *
     * Guardrails:
     * 1. Prioritizes the currently focused (`FOCUS_INPUT`) editable field (blocking passwords & browser URL bars).
     * 2. If no field is focused, NEVER blindly fills the first EditText (which is often a Search/URL bar).
     *    Instead collects candidate editable fields, strictly excludes search/address bars, and only fills
     *    when a safe, unambiguous answer/input target exists (preferring numeric/answer-hinted fields).
     * 3. Returns `false` when no safe target is found so the caller copies cleanly to clipboard.
     */
    fun autoFillAnswer(answer: String, anchorX: Int = -1, anchorY: Int = -1): Boolean {
        if (isActiveWindowSensitive()) return false
        val roots = getActiveRoots()
        if (roots.isEmpty()) return false
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        try {
            val args = android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, answer)
            }

            // 1. Try currently focused input node first
            for (root in roots) {
                val focusedNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                if (focusedNode != null) {
                    try {
                        val bounds = Rect()
                        focusedNode.getBoundsInScreen(bounds)
                        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusedNode.hintText?.toString() else null
                        val isBlocked = isSearchOrAddressField(
                            viewIdResourceName = focusedNode.viewIdResourceName,
                            hintText = hint,
                            contentDescription = focusedNode.contentDescription?.toString(),
                            currentText = focusedNode.text?.toString(),
                            inputType = focusedNode.inputType,
                            topPx = bounds.top,
                            screenHeightPx = screenH,
                            packageName = focusedNode.packageName?.toString(),
                            isExplicitlyFocused = true
                        )
                        if (focusedNode.isEditable && !focusedNode.isPassword && !isBlocked &&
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

            // 2. Fallback: Collect safe non-search editable nodes and rank them carefully
            data class EditableCandidate(val node: AccessibilityNodeInfo, val score: Double)
            val candidates = mutableListOf<EditableCandidate>()

            fun collectSafeEditables(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 25) return
                if (node.isPassword || InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(node.packageName?.toString())) {
                    return
                }
                try {
                    if (node.isEditable && node.isVisibleToUser && node.isEnabled) {
                        val bounds = Rect()
                        node.getBoundsInScreen(bounds)
                        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() else null
                        val isSearchOrUrl = isSearchOrAddressField(
                            viewIdResourceName = node.viewIdResourceName,
                            hintText = hint,
                            contentDescription = node.contentDescription?.toString(),
                            currentText = node.text?.toString(),
                            inputType = node.inputType,
                            topPx = bounds.top,
                            screenHeightPx = screenH,
                            packageName = node.packageName?.toString(),
                            isExplicitlyFocused = false
                        )
                        if (!isSearchOrUrl && bounds.width() > 20 && bounds.height() > 20) {
                            val meta = "${node.viewIdResourceName.orEmpty()} ${hint.orEmpty()} ${node.contentDescription?.toString().orEmpty()}".lowercase()
                            var score = 10.0
                            if (ANSWER_FIELD_TOKENS.any { meta.contains(it) }) score += 50.0
                            val inputClass = node.inputType and android.text.InputType.TYPE_MASK_CLASS
                            if (inputClass == android.text.InputType.TYPE_CLASS_NUMBER || inputClass == android.text.InputType.TYPE_CLASS_PHONE) {
                                score += 35.0
                            }
                            if (node.text.isNullOrBlank()) score += 15.0
                            if (anchorX >= 0 && anchorY >= 0) {
                                val dist = Math.hypot((bounds.centerX() - anchorX).toDouble(), (bounds.centerY() - anchorY).toDouble())
                                score += (30.0 - dist * 0.04).coerceAtLeast(0.0)
                            }
                            candidates.add(EditableCandidate(AccessibilityNodeInfo.obtain(node), score))
                        }
                    }
                    val count = node.childCount
                    for (i in 0 until count) {
                        val child = node.getChild(i) ?: continue
                        try {
                            collectSafeEditables(child, depth + 1)
                        } finally {
                            try { child.recycle() } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Error collecting editable candidates", e, TAG)
                }
            }

            try {
                for (root in roots) {
                    collectSafeEditables(root, 0)
                }

                // Fill ONLY if there is a clear high-confidence target (answer/numeric hint OR single unambiguous safe input)
                val best = candidates.maxByOrNull { it.score }
                val isSafeUnambiguous = best != null && (candidates.size == 1 || best.score >= 55.0)
                if (isSafeUnambiguous && best != null) {
                    best.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    val performed = best.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    if (performed) {
                        Logger.i("AutoFill successful on verified safe editable candidate (score=${best.score})", TAG)
                        return true
                    }
                }
            } finally {
                candidates.forEach {
                    try { it.node.recycle() } catch (_: Exception) {}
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

        fun isOwnOverlayNode(node: AccessibilityNodeInfo): Boolean {
            val desc = node.contentDescription?.toString()
            if (desc == SIGMA_OVERLAY_IGNORE_TAG) return true
            val txt = node.text?.toString()?.trim()
            if (txt != null && txt in OWN_OVERLAY_TEXT_MARKERS) return true
            return false
        }

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 30) return
            if (node.isPassword) return
            if (isOwnOverlayNode(node)) return
            val nodePkg = node.packageName?.toString()
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(nodePkg)) return
            try {
                val rawText = if (node.isVisibleToUser) {
                    (node.text?.toString() ?: node.contentDescription?.toString())?.trim()
                } else {
                    null
                }
                if (!rawText.isNullOrBlank() && rawText != SIGMA_OVERLAY_IGNORE_TAG && rawText !in OWN_OVERLAY_TEXT_MARKERS) {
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

                            // 4. Math expression affinity (ensures equations/word problems beat card titles)
                            val isMathCandidate = EquationNormalizer.isLikelyMathExpression(rawText)
                            val mathExpressionBonus = if (isMathCandidate) 55.0 else -35.0

                            // 5. Depth specificity bonus (leaf nodes are deeper in AST)
                            val depthBonus = (depth * 1.5).coerceAtMost(25.0)

                            // 6. Class affinity
                            val className = node.className?.toString() ?: ""
                            val classBonus = when {
                                className.contains("TextView", ignoreCase = true) || className.contains("EditText", ignoreCase = true) -> 20.0
                                className.contains("Math", ignoreCase = true) || className.contains("Formula", ignoreCase = true) -> 30.0
                                className.contains("ViewGroup", ignoreCase = true) || className.contains("Layout", ignoreCase = true) -> -25.0
                                else -> 0.0
                            }

                            val totalScore = containmentWeight + areaWeight + mathDensityWeight + mathExpressionBonus + depthBonus + classBonus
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

    /**
     * Collects visible, non-password, non-overlay screen text nodes with bounding boxes
     * for [ContextAwareTextDetector] (Hi Translate-style Word / Sentence / Paragraph / Math detection).
     */
    fun collectVisibleTextBlocks(maxDepth: Int = 30, maxBlocks: Int = 260): List<TextBoundingBlock> {
        if (isActiveWindowSensitive()) return emptyList()
        val roots = getActiveRoots()
        if (roots.isEmpty()) return emptyList()
        val blocks = mutableListOf<TextBoundingBlock>()

        fun isOwnOverlayNode(node: AccessibilityNodeInfo): Boolean {
            val desc = node.contentDescription?.toString()
            if (desc == SIGMA_OVERLAY_IGNORE_TAG) return true
            val txt = node.text?.toString()?.trim()
            if (txt != null && txt in OWN_OVERLAY_TEXT_MARKERS) return true
            return false
        }

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > maxDepth || blocks.size >= maxBlocks) return
            if (node.isPassword) return
            if (isOwnOverlayNode(node)) return
            val nodePkg = node.packageName?.toString()
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(nodePkg)) return

            try {
                if (node.isVisibleToUser) {
                    val rawText = (node.text?.toString() ?: node.contentDescription?.toString())?.trim()
                    if (!rawText.isNullOrBlank() && rawText != SIGMA_OVERLAY_IGNORE_TAG && rawText !in OWN_OVERLAY_TEXT_MARKERS) {
                        val bounds = Rect()
                        node.getBoundsInScreen(bounds)
                        if (bounds.width() > 0 && bounds.height() > 0) {
                            blocks.add(
                                TextBoundingBlock(
                                    text = rawText,
                                    bounds = bounds,
                                    depth = depth,
                                    className = node.className?.toString().orEmpty()
                                )
                            )
                        }
                    }
                }

                val count = node.childCount
                for (i in 0 until count) {
                    if (blocks.size >= maxBlocks) break
                    val child = node.getChild(i) ?: continue
                    try {
                        traverse(child, depth + 1)
                    } finally {
                        try { child.recycle() } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Logger.e("Error collecting visible text blocks", e, TAG)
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
        return blocks
    }

    /**
     * Hi Translate-style Context-Aware Text Detection centered at lifted magnifier coordinates ([x], [y]).
     * Recognizes Single Word, Complete Sentence, Complete Paragraph, or Math Expressions in reading order.
     */
    fun scanContextNearPoint(x: Float, y: Float): ContextTextDetectionResult? {
        val blocks = collectVisibleTextBlocks()
        if (blocks.isEmpty()) return null
        return ContextAwareTextDetector.detectContextAtPoint(x.toInt(), y.toInt(), blocks)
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
        latestDetectedMath = null
        try { ocrExecutor.shutdown() } catch (_: Exception) {}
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
        if (isActiveWindowSensitive()) return emptyList()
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

        // Prioritize multi-line word problems & center-best solvable equations via selectBestOcrMathCandidate
        val ranked = mutableListOf<String>()
        selectBestOcrMathCandidate(allTexts.joinToString("\n"))?.let { best ->
            if (best.isNotBlank()) ranked.add(best)
        }
        for (raw in allTexts) {
            val trimmed = raw.trim()
            if (isLikelyMathExpression(trimmed)) {
                val cleaned = cleanMathString(trimmed)
                if (cleaned.isNotBlank()) ranked.add(cleaned)
            }
        }
        return ranked.distinct()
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
            if (node.contentDescription?.toString() == SIGMA_OVERLAY_IGNORE_TAG) return
            val packageName = node.packageName?.toString()
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(packageName)) return
            try {
                val nodeText = (node.text?.toString() ?: node.contentDescription?.toString())?.trim()
                if (!nodeText.isNullOrBlank() && nodeText != SIGMA_OVERLAY_IGNORE_TAG && nodeText !in OWN_OVERLAY_TEXT_MARKERS) {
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
                            val mathExpressionBonus = if (EquationNormalizer.isLikelyMathExpression(nodeText)) 55.0 else -35.0
                            val depthBonus = (depth * 1.5).coerceAtMost(25.0)
                            val className = node.className?.toString() ?: ""
                            val classBonus = when {
                                className.contains("TextView", ignoreCase = true) || className.contains("EditText", ignoreCase = true) -> 20.0
                                className.contains("Math", ignoreCase = true) -> 30.0
                                className.contains("ViewGroup", ignoreCase = true) || className.contains("Layout", ignoreCase = true) -> -25.0
                                else -> 0.0
                            }
                            val score = containmentWeight + areaWeight + mathDensityWeight + mathExpressionBonus + depthBonus + classBonus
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
     * Level 2: Captures a clean screen Bitmap on Android 11+ (API 30+) using the
     * Accessibility `takeScreenshot()` API. On Android 8–10 (API 26–29), returns null
     * cleanly so callers fall back to instant Accessibility text extraction without
     * requiring a separate MediaProjection foreground service permission.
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
            onResult(null)
        }
    }

    /**
     * Level 2: Target Area OCR for Drag-and-Aim Lens & Area Snip.
     * Uses Accessibility `takeScreenshot` (API 30+) with on-device ML Kit Dual-Script OCR
     * off the main thread, and falls back to Accessibility node text on API 26–29.
     */
    fun extractMathWithOcrAtPosition(
        screenX: Int,
        screenY: Int,
        boxWidthPx: Int,
        boxHeightPx: Int,
        onBitmapCaptured: (() -> Unit)? = null,
        onResult: (detectedMath: String?, croppedBitmap: Bitmap?) -> Unit
    ) {
        captureScreenBitmap { fullBitmap ->
            onBitmapCaptured?.invoke()
            if (fullBitmap == null) {
                val fallbackText = extractTextAtPosition(screenX, screenY)
                onResult(fallbackText, null)
                return@captureScreenBitmap
            }

            ocrExecutor.execute {
                try {
                    val cropLeft = (screenX - boxWidthPx / 2).coerceIn(0, (fullBitmap.width - 1).coerceAtLeast(0))
                    val cropTop = (screenY - boxHeightPx / 2).coerceIn(0, (fullBitmap.height - 1).coerceAtLeast(0))
                    val cropWidth = boxWidthPx.coerceIn(1, (fullBitmap.width - cropLeft).coerceAtLeast(1))
                    val cropHeight = boxHeightPx.coerceIn(1, (fullBitmap.height - cropTop).coerceAtLeast(1))

                    val rawCropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                    try { fullBitmap.recycle() } catch (_: Exception) {}

                    val processedBitmap = preprocessOcrBitmap(rawCropped)
                    val ocrProcessor = com.sigmamath.solver.core.util.MathOcrProcessor()
                    try {
                        val combinedText = ocrProcessor.recognizeBitmap(
                            bitmap = processedBitmap,
                            forceHighContrastFallback = true,
                            preferDevanagariIfPresent = true
                        )
                        val bestMath = selectBestOcrMathCandidate(combinedText)
                        onResult(bestMath, rawCropped)
                    } catch (e: Exception) {
                        Logger.e("ML Kit Target OCR error", e, TAG)
                        onResult(null, rawCropped)
                    } finally {
                        ocrProcessor.close()
                        if (processedBitmap !== rawCropped && !processedBitmap.isRecycled) {
                            try { processedBitmap.recycle() } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Error in extractMathWithOcrAtPosition", e, TAG)
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(null, null)
                }
            }
        }
    }

    /**
     * Context-aware OCR fallback around lifted magnifier coordinates ([screenX], [screenY]) for PDFs/Images:
     * returns either the best math expression OR the clean recognized Word/Sentence/Paragraph text.
     */
    fun extractContextWithOcrAtPosition(
        screenX: Int,
        screenY: Int,
        boxWidthPx: Int,
        boxHeightPx: Int,
        onBitmapCaptured: (() -> Unit)? = null,
        onResult: (result: ContextTextDetectionResult?, croppedBitmap: Bitmap?) -> Unit
    ) {
        captureScreenBitmap { fullBitmap ->
            onBitmapCaptured?.invoke()
            if (fullBitmap == null) {
                val fallback = scanContextNearPoint(screenX.toFloat(), screenY.toFloat())
                onResult(fallback, null)
                return@captureScreenBitmap
            }

            ocrExecutor.execute {
                try {
                    val cropLeft = (screenX - boxWidthPx / 2).coerceIn(0, (fullBitmap.width - 1).coerceAtLeast(0))
                    val cropTop = (screenY - boxHeightPx / 2).coerceIn(0, (fullBitmap.height - 1).coerceAtLeast(0))
                    val cropWidth = boxWidthPx.coerceIn(1, (fullBitmap.width - cropLeft).coerceAtLeast(1))
                    val cropHeight = boxHeightPx.coerceIn(1, (fullBitmap.height - cropTop).coerceAtLeast(1))

                    val rawCropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                    try { fullBitmap.recycle() } catch (_: Exception) {}

                    val processedBitmap = preprocessOcrBitmap(rawCropped)
                    val ocrProcessor = com.sigmamath.solver.core.util.MathOcrProcessor()
                    try {
                        val combinedText = ocrProcessor.recognizeBitmap(
                            bitmap = processedBitmap,
                            forceHighContrastFallback = true,
                            preferDevanagariIfPresent = true
                        )
                        val cropBounds = Rect(cropLeft, cropTop, cropLeft + cropWidth, cropTop + cropHeight)
                        val bestMath = selectBestOcrMathCandidate(combinedText)
                        val detected = if (!bestMath.isNullOrBlank()) {
                            ContextTextDetectionResult(
                                text = bestMath,
                                scope = TextRecognitionScope.MATH,
                                isMath = true,
                                targetX = screenX,
                                targetY = screenY,
                                bounds = cropBounds,
                                lineCount = combinedText.lines().count { it.isNotBlank() }.coerceAtLeast(1)
                            )
                        } else {
                            val cleanLines = combinedText.lines()
                                .map { it.trim() }
                                .filter { it.isNotBlank() && it !in OWN_OVERLAY_TEXT_MARKERS }
                            val joined = cleanLines.joinToString(" ").trim()
                            if (joined.length >= 2) {
                                val scope = ContextAwareTextDetector.classifyScope(joined, cleanLines.size)
                                ContextTextDetectionResult(
                                    text = joined,
                                    scope = scope,
                                    isMath = scope == TextRecognitionScope.MATH,
                                    targetX = screenX,
                                    targetY = screenY,
                                    bounds = cropBounds,
                                    lineCount = cleanLines.size.coerceAtLeast(1)
                                )
                            } else {
                                null
                            }
                        }
                        onResult(detected, rawCropped)
                    } catch (e: Exception) {
                        Logger.e("ML Kit Context OCR error", e, TAG)
                        onResult(null, rawCropped)
                    } finally {
                        ocrProcessor.close()
                        if (processedBitmap !== rawCropped && !processedBitmap.isRecycled) {
                            try { processedBitmap.recycle() } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Error in extractContextWithOcrAtPosition", e, TAG)
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(null, null)
                }
            }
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
     * Level 2: Full-Screen OCR for Scan Screen Button (supported on Android 8+ / API 26+).
     * Takes screenshot and runs On-Device ML Kit Dual-Script OCR off the main thread.
     */
    fun extractMathWithOcrFullScreen(
        onResult: (equations: List<String>, fullBitmap: Bitmap?) -> Unit
    ) {
        captureScreenBitmap { fullBitmap ->
            if (fullBitmap == null) {
                onResult(emptyList(), null)
                return@captureScreenBitmap
            }

            ocrExecutor.execute {
                val ocrProcessor = com.sigmamath.solver.core.util.MathOcrProcessor()
                try {
                    val recognizedText = ocrProcessor.recognizeBitmap(
                        bitmap = fullBitmap,
                        forceHighContrastFallback = false,
                        preferDevanagariIfPresent = true
                    )
                    val ranked = mutableListOf<String>()
                    selectBestOcrMathCandidate(recognizedText)?.let { best ->
                        if (best.isNotBlank()) ranked.add(best)
                    }
                    recognizedText.lines()
                        .map { it.trim() }
                        .filter { it.isNotBlank() && isLikelyMathExpression(it) }
                        .map { cleanMathString(it) }
                        .filter { it.isNotBlank() }
                        .forEach { ranked.add(it) }
                    onResult(ranked.distinct(), fullBitmap)
                } catch (e: Exception) {
                    Logger.e("Error processing full screen OCR", e, TAG)
                    onResult(emptyList(), fullBitmap)
                } finally {
                    ocrProcessor.close()
                }
            }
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
        if (node.contentDescription?.toString() == SIGMA_OVERLAY_IGNORE_TAG) return
        val ownTextCheck = node.text?.toString()?.trim()
        if (ownTextCheck != null && ownTextCheck in OWN_OVERLAY_TEXT_MARKERS) return
        val packageName = node.packageName?.toString()
        if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(packageName)) return

        try {
            val text = ownTextCheck
            val desc = node.contentDescription?.toString()?.trim()
            if (!text.isNullOrBlank() && node.isVisibleToUser && text != SIGMA_OVERLAY_IGNORE_TAG) {
                list.add(text)
            } else if (!desc.isNullOrBlank() && node.isVisibleToUser && desc != SIGMA_OVERLAY_IGNORE_TAG && desc !in OWN_OVERLAY_TEXT_MARKERS) {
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


