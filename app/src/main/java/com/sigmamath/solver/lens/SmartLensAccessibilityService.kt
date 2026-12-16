package com.sigmamath.solver.lens

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.sigmamath.solver.core.util.Logger
import com.sigmamath.solver.core.util.MathOcrProcessor
import java.util.concurrent.RejectedExecutionException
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
            "शब्द", "वाक्य", "पैराग्राफ़", "गणित", "Σ गणित",
            "Word", "Sentence", "Paragraph", "Math", "Σ Math",
            "लक्ष्य खोज रहे हैं...", "Scanning target...",
            "🔍 सवाल पर ले जाएँ • छोड़ने पर OCR", "🔍 Aim at math • Release for OCR",
            "सवाल पर ले जाएँ • छोड़ने पर OCR", "Aim at math • Release for OCR",
            "सवाल पर रोकें या छोड़ें • लाइव OCR", "Hold steady or release • Live OCR",
            "सवाल पर आधा सेकंड रोकें या छोड़ें — तुरंत हल दिखेगा", "Hold 0.5s or drop on a question to scan",
            "Hold 0.5s or drop on math — live answer",
            "गणित या सवाल पर ले जाएँ — तुरंत प्रीव्यू व हल दिखेगा", "Aim at math or text — live preview & answer",
            "टेक्स्ट या सवाल पर ले जाएँ", "Aim at text or math",
            "लाइव OCR स्कैन हो रहा है...", "Scanning Live OCR...",
            "स्कैन हो रहा है...", "सवाल स्कैन हो रहा है...", "Scanning question...",
            "तुरंत हल ✓ • छोड़ें", "Solved ✓ • Release",
            "छोड़ें — हल देखें", "Release to solve",
            "छोड़ें — कॉपी/हल", "Release to view"
        )
        var instance: SmartLensAccessibilityService? = null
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
         * 3. For symbolic crops, extracts clean embedded equations (stripping question prefixes &
         *    trailing instructions) and picks the best solvable math expression closest to the
         *    crop center (where the user actually aimed!).
         */
        fun selectBestOcrMathCandidate(rawOcrText: String): String? {
            val lines = rawOcrText.lines().map { it.trim() }.filter { it.isNotBlank() && it !in OWN_OVERLAY_TEXT_MARKERS }
            if (lines.isEmpty()) return null

            val nonHeadingLines = lines.filterNot {
                isLikelyHeadingLine(it) || EquationNormalizer.isMcqOptionLine(it)
            }
            if (nonHeadingLines.isEmpty()) return null

            // 1. Check if consecutive prose lines form a solvable multi-line Word Problem
            val proseLines = nonHeadingLines.filter { line ->
                val isPureSymbolic = line.contains("=") || line.contains("∫") ||
                        Regex("""(?i)\b(det|inv|trace|transpose|d/dx|log\d*|sin|cos|tan)\s*\(""").containsMatchIn(line) ||
                        EquationNormalizer.extractCleanMathFromLine(line) != null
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

            // 2. Score each non-heading candidate line (prefer solver-verified math closest to vertical center)
            val midIdx = (nonHeadingLines.size - 1) / 2.0
            var bestCandidate: String? = null
            var bestScore = Double.NEGATIVE_INFINITY

            for ((idx, line) in nonHeadingLines.withIndex()) {
                val verifiedMatch = SmartLensMathExtractor.extractBestSolvable(line)
                val extractedClean = verifiedMatch?.expression
                    ?: EquationNormalizer.extractCleanMathFromLine(line)
                    ?: EquationNormalizer.normalize(line)

                val looksMath = verifiedMatch != null ||
                    EquationNormalizer.isLikelyMathExpression(line) ||
                    EquationNormalizer.isLikelyMathExpression(extractedClean)
                if (!looksMath || extractedClean.isBlank()) continue

                var score = 0.0
                if (verifiedMatch != null || com.sigmamath.solver.data.engine.SmartMathEngine.canSolve(extractedClean)) {
                    score += 110.0
                }
                // Center proximity (user aimed the bubble crosshair at the middle of the crop)
                score += (28.0 - kotlin.math.abs(idx - midIdx) * 10.0).coerceAtLeast(0.0)
                if (extractedClean.contains("=") || extractedClean.contains("∫") || extractedClean.contains("^") ||
                    Regex("""(?i)\b(det|inv|trace|transpose|d/dx|log\d*|sin|cos|tan|sum|nCr|nPr)\b""").containsMatchIn(extractedClean)
                ) {
                    score += 18.0
                }
                if (com.sigmamath.solver.data.engine.WordProblemSolver.canSolve(extractedClean)) {
                    score += 15.0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestCandidate = extractedClean
                }
            }

            if (bestCandidate != null) return bestCandidate

            // 3. Fallback: join remaining non-heading lines if combined form is valid math/word problem
            val mergedAll = EquationNormalizer.normalize(nonHeadingLines.joinToString(" "))
            val mergedMatch = SmartLensMathExtractor.extractBestSolvable(mergedAll)
            if (mergedMatch != null) return mergedMatch.expression
            return if (EquationNormalizer.isLikelyMathExpression(mergedAll) ||
                com.sigmamath.solver.data.engine.SmartMathEngine.canSolve(mergedAll)
            ) {
                mergedAll
            } else {
                null
            }
        }

        private val YEAR_RANGE_REGEX = Regex("""^\s*(19|20)\d{2}\s*[-–—]\s*(19|20)\d{2}\s*$""")
        private val DISCOUNT_OFF_REGEX = Regex("""(?i)^\s*\d+(\.\d+)?\s*%\s*(off|discount|cashback|छूट|ऑफ़)?\s*$""")
        private val PAGE_COUNTER_REGEX = Regex("""^\s*\d{1,3}\s*/\s*\d{1,3}\s*$""")

        /**
         * Rejects UI clutter that happens to contain digits/symbols (discount pills like "20% off",
         * page counters like "1/5", year ranges like "2024 - 2025", timestamps, pure percentages)
         * so Screen Scan does not short-circuit and skip real equations or full-screen OCR.
         */
        fun isTrivialScreenNoise(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.length < 3) return true
            if (trimmed in OWN_OVERLAY_TEXT_MARKERS) return true
            if (EquationNormalizer.isMcqOptionLine(trimmed)) return true
            if (DATE_PATTERN.matcher(trimmed).matches()) return true
            if (TIME_PATTERN.matcher(trimmed).matches()) return true
            if (PHONE_PATTERN.matcher(trimmed).matches()) return true
            if (IP_PATTERN.matcher(trimmed).matches()) return true
            if (YEAR_RANGE_REGEX.matches(trimmed)) return true
            if (DISCOUNT_OFF_REGEX.matches(trimmed)) return true
            if (PAGE_COUNTER_REGEX.matches(trimmed)) return true
            return false
        }

        /**
         * Collects and ranks up to [maxCount] distinct, solver-verified math equations from a screen
         * scan (Accessibility nodes and/or full-screen OCR lines), rejecting trivial UI noise.
         */
        fun collectRankedScreenScanCandidates(rawLines: List<String>, maxCount: Int = 5): List<String> {
            val scored = linkedMapOf<String, Double>()

            fun register(raw: String, bonus: Double = 0.0) {
                val trimmed = raw.trim()
                if (trimmed.isBlank() || isTrivialScreenNoise(trimmed)) return
                val verified = SmartLensMathExtractor.extractBestSolvable(trimmed)
                val expr = (verified?.expression ?: EquationNormalizer.normalize(trimmed)).trim()
                if (expr.isBlank() || isTrivialScreenNoise(expr)) return

                val solvable = verified != null ||
                    com.sigmamath.solver.data.engine.SmartMathEngine.canSolve(expr) ||
                    com.sigmamath.solver.data.engine.WordProblemSolver.canSolve(expr)
                if (!solvable) return

                var score = 100.0 + bonus
                if (expr.contains("=")) score += 25.0
                if (Regex("""(?i)\b(det|inv|trace|transpose|d/dx|log\d*|sin|cos|tan|sum|nCr|nPr)\b""").containsMatchIn(expr) ||
                    expr.contains("∫") || expr.contains("^") || expr.contains("√")
                ) {
                    score += 20.0
                }
                val opCount = expr.count { it in "+-*/×÷^=√%" }
                score += (opCount * 6.0).coerceAtMost(30.0)
                if (com.sigmamath.solver.data.engine.WordProblemSolver.canSolve(expr)) score += 18.0

                val key = expr.lowercase().replace("\\s+".toRegex(), " ")
                val existing = scored[expr]
                if (scored.keys.none { it.lowercase().replace("\\s+".toRegex(), " ") == key }) {
                    scored[expr] = score
                } else if (existing != null && score > existing) {
                    scored[expr] = score
                }
            }

            selectBestOcrMathCandidate(rawLines.joinToString("\n"))?.let { best ->
                register(best, bonus = 30.0)
            }
            for (line in rawLines) {
                register(line)
            }

            return scored.entries
                .sortedByDescending { it.value }
                .map { it.key }
                .take(maxCount)
        }
        /**
         * Inspects an accessibility node subtree for any visible password field (`isPassword == true`)
         * with strict depth and node-count caps so screenshot capture never runs over login/PIN screens
         * even in unlisted apps that omit `FLAG_SECURE`.
         */
        @Suppress("DEPRECATION")
        fun containsVisiblePasswordNode(
            root: AccessibilityNodeInfo?,
            maxDepth: Int = 25,
            maxVisitedNodes: Int = 400
        ): Boolean {
            if (root == null) return false
            var visited = 0

            fun scan(node: AccessibilityNodeInfo?, depth: Int, isRoot: Boolean): Boolean {
                if (node == null || depth > maxDepth || visited >= maxVisitedNodes) return false
                visited++
                try {
                    if (node.isPassword && node.isVisibleToUser) {
                        return true
                    }
                    val count = node.childCount
                    for (i in 0 until count) {
                        if (visited >= maxVisitedNodes) break
                        val child = node.getChild(i) ?: continue
                        val found = try {
                            scan(child, depth + 1, isRoot = false)
                        } finally {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                try { child.recycle() } catch (_: Exception) {}
                            }
                        }
                        if (found) return true
                    }
                } catch (_: Exception) {}
                return false
            }

            return scan(root, depth = 0, isRoot = true)
        }
    }

    private val ocrExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SigmaMath-Lens-OCR").apply { isDaemon = true }
    }
    private val screenshotCallbackExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SigmaMath-Lens-Shot").apply { isDaemon = true }
    }
    private val ocrProcessorLock = Any()
    private var sharedOcrProcessor: MathOcrProcessor? = null

    private val isServiceTornDown = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    private var currentForegroundPackage: String? = null

    private fun getOrCreateOcrProcessor(): MathOcrProcessor {
        synchronized(ocrProcessorLock) {
            return sharedOcrProcessor ?: MathOcrProcessor().also { sharedOcrProcessor = it }
        }
    }

    private fun closeSharedOcrProcessor() {
        synchronized(ocrProcessorLock) {
            try {
                sharedOcrProcessor?.close()
            } catch (_: Exception) {}
            sharedOcrProcessor = null
        }
    }

    private fun executeOnOcrThread(onRejected: (() -> Unit)? = null, task: () -> Unit) {
        if (ocrExecutor.isShutdown) {
            onRejected?.invoke()
            return
        }
        try {
            ocrExecutor.execute(task)
        } catch (_: RejectedExecutionException) {
            onRejected?.invoke()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceTornDown.set(false)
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

    // Read-only accessibility service: never injects text (ACTION_SET_TEXT) into third-party apps.
    // Users copy computed answers safely to the clipboard with 1-tap Copy.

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
                        recycleNodeCompat(child)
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
            roots.forEach { recycleNodeCompat(it) }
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
        var nextListItemGroupId = 0

        fun isOwnOverlayNode(node: AccessibilityNodeInfo): Boolean {
            val desc = node.contentDescription?.toString()
            if (desc == SIGMA_OVERLAY_IGNORE_TAG) return true
            val txt = node.text?.toString()?.trim()
            if (txt != null && txt in OWN_OVERLAY_TEXT_MARKERS) return true
            return false
        }

        fun isListContainerClass(className: String): Boolean {
            return className.contains("RecyclerView", ignoreCase = true) ||
                className.contains("ListView", ignoreCase = true) ||
                className.contains("AbsListView", ignoreCase = true)
        }

        fun traverse(node: AccessibilityNodeInfo?, depth: Int, listItemGroupId: Int) {
            if (node == null || depth > maxDepth || blocks.size >= maxBlocks) return
            if (node.isPassword) return
            if (isOwnOverlayNode(node)) return
            val nodePkg = node.packageName?.toString()
            if (InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(nodePkg)) return

            try {
                val className = node.className?.toString().orEmpty()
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
                                    className = className,
                                    containerGroupId = listItemGroupId
                                )
                            )
                        }
                    }
                }

                val isListContainer = isListContainerClass(className)
                val count = node.childCount
                for (i in 0 until count) {
                    if (blocks.size >= maxBlocks) break
                    val child = node.getChild(i) ?: continue
                    val childGroupId = if (isListContainer) ++nextListItemGroupId else listItemGroupId
                    try {
                        traverse(child, depth + 1, childGroupId)
                    } finally {
                        recycleNodeCompat(child)
                    }
                }
            } catch (e: Exception) {
                Logger.e("Error collecting visible text blocks", e, TAG)
            }
        }

        try {
            for (root in roots) {
                traverse(root, 0, 0)
            }
        } finally {
            roots.forEach { recycleNodeCompat(it) }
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
        isServiceTornDown.set(true)
        resetSensitiveOverlayLock()
        closeSharedOcrProcessor()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceTornDown.set(true)
        resetSensitiveOverlayLock()
        // Close immediately: MathOcrProcessor defers native client teardown until in-flight ML Kit tasks complete.
        closeSharedOcrProcessor()
        try { screenshotCallbackExecutor.shutdownNow() } catch (_: Exception) {}
        try { ocrExecutor.shutdownNow() } catch (_: Exception) {}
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
        val activePkg = currentForegroundPackage
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        val rootPkg = try { root?.packageName?.toString() } catch (_: Exception) { null }
        recycleNodeCompat(root)
        return InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(activePkg) ||
            InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(rootPkg)
    }

    /**
     * Checks whether the current screen must be shielded from screenshot capture:
     * 1. Active foreground/root/window package matches [InputIntelligenceManager.SensitiveAppManager].
     * 2. Any visible active window currently displays an `isPassword` accessibility input field
     *    (defense-in-depth alongside Android OS `FLAG_SECURE`).
     */
    internal fun isScreenProtectedFromScreenshot(): Boolean {
        if (isActiveWindowSensitive()) return true
        val roots = getActiveRoots()
        if (roots.isEmpty()) return false
        return try {
            roots.any { root ->
                val pkg = try { root.packageName?.toString() } catch (_: Exception) { null }
                InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(pkg) ||
                    containsVisiblePasswordNode(root)
            }
        } finally {
            roots.forEach { recycleNodeCompat(it) }
        }
    }

    @Suppress("DEPRECATION")
    private fun recycleNodeCompat(node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                node.recycle()
            } catch (_: Exception) {}
        }
    }

    private fun getActiveRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val ownPackage = applicationContext.packageName
        val activeRoot = rootInActiveWindow
        val activeRootPkg = try { activeRoot?.packageName?.toString() } catch (_: Exception) { null }
        val activeIsOwnOverlay = activeRoot?.contentDescription?.toString() == SIGMA_OVERLAY_IGNORE_TAG
        if (activeRoot != null && !activeIsOwnOverlay) {
            roots.add(activeRoot)
        } else {
            recycleNodeCompat(activeRoot)
        }
        try {
            for (w in windows) {
                val type = w.type
                if (type == AccessibilityWindowInfo.TYPE_SYSTEM ||
                    type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                    type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                ) {
                    continue
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER
                ) {
                    continue
                }
                val r = w.root ?: continue
                val rPkg = try { r.packageName?.toString() } catch (_: Exception) { null }
                val isOwnOverlayWindow = r.contentDescription?.toString() == SIGMA_OVERLAY_IGNORE_TAG ||
                    (rPkg == ownPackage && activeRootPkg != null && activeRootPkg != ownPackage)
                if (isOwnOverlayWindow) {
                    recycleNodeCompat(r)
                    continue
                }
                if (!roots.contains(r)) {
                    roots.add(r)
                } else {
                    recycleNodeCompat(r)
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
            roots.forEach { recycleNodeCompat(it) }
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
            if (!node.isVisibleToUser) return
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
                            recycleNodeCompat(child)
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
            roots.forEach { recycleNodeCompat(it) }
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
        if (isScreenProtectedFromScreenshot()) {
            Logger.d("Skipping screenshot capture: sensitive app or visible password screen detected", TAG)
            executeOnOcrThread(onRejected = { onResult(null) }) { onResult(null) }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (ocrExecutor.isShutdown || screenshotCallbackExecutor.isShutdown) {
                onResult(null)
                return
            }
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    screenshotCallbackExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshotResult: ScreenshotResult) {
                            val hardwareBuffer = screenshotResult.hardwareBuffer
                            var hwBitmap: Bitmap? = null
                            var softwareBitmap: Bitmap? = null
                            try {
                                val colorSpace = screenshotResult.colorSpace
                                hwBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                softwareBitmap = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (e: Exception) {
                                Logger.e("Error converting HardwareBuffer to Bitmap", e, TAG)
                                softwareBitmap = null
                            } finally {
                                runCatching {
                                    if (hwBitmap != null && !hwBitmap.isRecycled) {
                                        hwBitmap.recycle()
                                    }
                                }
                                runCatching { hardwareBuffer.close() }
                            }
                            onResult(softwareBitmap)
                        }

                        override fun onFailure(errorCode: Int) {
                            Logger.w("takeScreenshot callback failed with code: $errorCode", TAG)
                            onResult(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Logger.e("Error invoking takeScreenshot", e, TAG)
                executeOnOcrThread(onRejected = { onResult(null) }) { onResult(null) }
            }
        } else {
            executeOnOcrThread(onRejected = { onResult(null) }) { onResult(null) }
        }
    }

    /**
     * Detailed Target Area OCR for Area Snip: returns both the best math expression AND the
     * raw OCR text so callers can fall back to pre-filling the Quick Editor instead of discarding text.
     */
    fun extractMathWithOcrAtPositionDetailed(
        screenX: Int,
        screenY: Int,
        boxWidthPx: Int,
        boxHeightPx: Int,
        onBitmapCaptured: (() -> Unit)? = null,
        onResult: (detectedMath: String?, rawOcrText: String?, croppedBitmap: Bitmap?) -> Unit
    ) {
        captureScreenBitmap { fullBitmap ->
            if (isServiceTornDown.get()) {
                try { if (fullBitmap != null && !fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                onResult(null, null, null)
                return@captureScreenBitmap
            }
            onBitmapCaptured?.invoke()
            if (fullBitmap == null) {
                executeOnOcrThread(onRejected = { onResult(null, null, null) }) {
                    val fallbackText = if (isServiceTornDown.get()) null else extractTextAtPosition(screenX, screenY)
                    onResult(fallbackText, fallbackText, null)
                }
                return@captureScreenBitmap
            }

            executeOnOcrThread(
                onRejected = {
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(null, null, null)
                }
            ) {
                try {
                    if (isServiceTornDown.get() || isScreenProtectedFromScreenshot()) {
                        try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                        onResult(null, null, null)
                        return@executeOnOcrThread
                    }
                    val cropLeft = (screenX - boxWidthPx / 2).coerceIn(0, (fullBitmap.width - 1).coerceAtLeast(0))
                    val cropTop = (screenY - boxHeightPx / 2).coerceIn(0, (fullBitmap.height - 1).coerceAtLeast(0))
                    val cropWidth = boxWidthPx.coerceIn(1, (fullBitmap.width - cropLeft).coerceAtLeast(1))
                    val cropHeight = boxHeightPx.coerceIn(1, (fullBitmap.height - cropTop).coerceAtLeast(1))

                    val rawCropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                    try { fullBitmap.recycle() } catch (_: Exception) {}

                    val processedBitmap = preprocessOcrBitmap(rawCropped)
                    try {
                        val ocrProcessor = getOrCreateOcrProcessor()
                        val combinedText = ocrProcessor.recognizeBitmap(
                            bitmap = processedBitmap,
                            forceHighContrastFallback = true,
                            preferDevanagariIfPresent = true
                        )
                        if (isServiceTornDown.get() || ocrProcessor.isProcessorClosed() || Thread.currentThread().isInterrupted) {
                            try { if (!rawCropped.isRecycled) rawCropped.recycle() } catch (_: Exception) {}
                            onResult(null, null, null)
                            return@executeOnOcrThread
                        }
                        val bestMath = selectBestOcrMathCandidate(combinedText)
                        onResult(bestMath, combinedText, rawCropped)
                    } catch (e: Exception) {
                        Logger.e("ML Kit Target OCR error", e, TAG)
                        onResult(null, null, rawCropped)
                    } finally {
                        if (processedBitmap !== rawCropped && !processedBitmap.isRecycled) {
                            try { processedBitmap.recycle() } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("Error in extractMathWithOcrAtPositionDetailed", e, TAG)
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(null, null, null)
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
            if (isServiceTornDown.get()) {
                try { if (fullBitmap != null && !fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                onResult(null, null)
                return@captureScreenBitmap
            }
            onBitmapCaptured?.invoke()
            if (fullBitmap == null) {
                executeOnOcrThread(onRejected = { onResult(null, null) }) {
                    val fallback = if (isServiceTornDown.get()) null else scanContextNearPoint(screenX.toFloat(), screenY.toFloat())
                    onResult(fallback, null)
                }
                return@captureScreenBitmap
            }

            executeOnOcrThread(
                onRejected = {
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(null, null)
                }
            ) {
                try {
                    if (isServiceTornDown.get() || isScreenProtectedFromScreenshot()) {
                        try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                        onResult(null, null)
                        return@executeOnOcrThread
                    }
                    val cropLeft = (screenX - boxWidthPx / 2).coerceIn(0, (fullBitmap.width - 1).coerceAtLeast(0))
                    val cropTop = (screenY - boxHeightPx / 2).coerceIn(0, (fullBitmap.height - 1).coerceAtLeast(0))
                    val cropWidth = boxWidthPx.coerceIn(1, (fullBitmap.width - cropLeft).coerceAtLeast(1))
                    val cropHeight = boxHeightPx.coerceIn(1, (fullBitmap.height - cropTop).coerceAtLeast(1))

                    val rawCropped = Bitmap.createBitmap(fullBitmap, cropLeft, cropTop, cropWidth, cropHeight)
                    try { fullBitmap.recycle() } catch (_: Exception) {}

                    val processedBitmap = preprocessOcrBitmap(rawCropped)
                    try {
                        val ocrProcessor = getOrCreateOcrProcessor()
                        val combinedText = ocrProcessor.recognizeBitmap(
                            bitmap = processedBitmap,
                            forceHighContrastFallback = true,
                            preferDevanagariIfPresent = true
                        )
                        if (isServiceTornDown.get() || ocrProcessor.isProcessorClosed() || Thread.currentThread().isInterrupted) {
                            try { if (!rawCropped.isRecycled) rawCropped.recycle() } catch (_: Exception) {}
                            onResult(null, null)
                            return@executeOnOcrThread
                        }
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
     * Level 2: Full-Screen OCR for Scan Screen Button (API 30+ `takeScreenshot` with graceful
     * empty fallback on API 26–29 where Accessibility text extraction runs first).
     * Takes screenshot and runs On-Device ML Kit Dual-Script OCR off the main thread.
     */
    fun extractMathWithOcrFullScreen(
        onResult: (equations: List<String>, fullBitmap: Bitmap?) -> Unit
    ) {
        captureScreenBitmap { fullBitmap ->
            if (isServiceTornDown.get()) {
                try { if (fullBitmap != null && !fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                onResult(emptyList(), null)
                return@captureScreenBitmap
            }
            if (fullBitmap == null) {
                onResult(emptyList(), null)
                return@captureScreenBitmap
            }

            executeOnOcrThread(
                onRejected = {
                    try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                    onResult(emptyList(), null)
                }
            ) {
                try {
                    if (isServiceTornDown.get() || isScreenProtectedFromScreenshot()) {
                        try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                        onResult(emptyList(), null)
                        return@executeOnOcrThread
                    }
                    val ocrProcessor = getOrCreateOcrProcessor()
                    val recognizedText = ocrProcessor.recognizeBitmap(
                        bitmap = fullBitmap,
                        forceHighContrastFallback = true,
                        preferDevanagariIfPresent = true
                    )
                    if (isServiceTornDown.get() || ocrProcessor.isProcessorClosed() || Thread.currentThread().isInterrupted) {
                        try { if (!fullBitmap.isRecycled) fullBitmap.recycle() } catch (_: Exception) {}
                        onResult(emptyList(), null)
                        return@executeOnOcrThread
                    }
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
                        recycleNodeCompat(child)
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


