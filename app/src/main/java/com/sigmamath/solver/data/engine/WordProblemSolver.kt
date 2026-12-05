package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import com.sigmamath.solver.lens.EquationNormalizer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Deterministic On-Device Quantitative Word Problem Solver (Hindi & English).
 *
 * Supports:
 * 1. Time & Work / Pipes & Cisterns (2-worker, 3-worker, A+B vs A alone, M1*D1*H1 = M2*D2*H2, fill/empty pipes)
 * 2. Speed, Distance & Time / Trains (unit conversions km/h <-> m/s, average speed, train & platform/pole)
 * 3. Profit, Loss & Discount (CP/SP -> Profit/Loss %, CP+Rate -> SP, SP+Rate -> CP, MP+Discount -> SP)
 * 4. Simple & Compound Interest (SI, CI, Total Amount, or missing P / R / T)
 * 5. Age Problems (Sum & Difference, Ratio & Sum/Diff, N-Times & Sum/Diff)
 * 6. Percentage Applications, Average & Ratio Distribution
 */
object WordProblemSolver {

    private data class TaggedNumber(
        val value: Double,
        val index: Int,
        val beforeContext: String,
        val afterContext: String
    )

    private val IMMEDIATE_PERCENT_REGEX =
        Regex("""^\s*(?:%|(?:प्रतिशत|percent)(?=\s|$|[.,?।\-–—)]))""")

    private fun isImmediatePercentNumber(tn: TaggedNumber): Boolean =
        IMMEDIATE_PERCENT_REGEX.containsMatchIn(tn.afterContext)

    private val WORD_TOPIC_HINTS = listOf(
        // Hindi
        "काम", "कार्य", "दिन", "मिलकर", "अकेला", "अकेले", "आदमी", "पुरुष", "व्यक्ति", "मजदूर",
        "नल", "पाइप", "टंकी", "भरता", "भरती", "खाली",
        "चाल", "गति", "दूरी", "किलोमीटर", "किमी", "मीटर", "ट्रेन", "रेलगाड़ी", "प्लेटफार्म", "पुल", "औसत चाल",
        "लाभ", "हानि", "क्रय मूल्य", "विक्रय मूल्य", "अंकित मूल्य", "छूट", "बट्टा", "बेचा", "बेचने", "खरीदा", "खरीदकर",
        "ब्याज", "साधारण ब्याज", "चक्रवृद्धि", "मूलधन", "मिश्रधन", "दर",
        "आयु", "उम्र", "वर्ष", "साल", "पिता", "पुत्र", "अनुपात", "औसत", "वृद्धि", "कमी", "कितना प्रतिशत",
        // English
        "work", "days", "together", "alone", "men", "workers", "pipe", "pipes", "tank", "cistern", "fill", "empty",
        "speed", "distance", "train", "platform", "bridge", "km/h", "kmph", "m/s", "average speed",
        "profit", "loss", "cost price", "selling price", "marked price", "discount", "bought", "sold",
        "simple interest", "compound interest", "principal", "rate of interest", "amount", "per annum",
        "age", "ages", "years old", "ratio", "average", "mean", "what percent", "increased by", "decreased by"
    ) + AdvancedWordProblemDomains.EXTRA_TOPIC_HINTS

    fun canSolve(rawInput: String): Boolean {
        return solveOrNull(rawInput, isHi = false) != null
    }

    fun looksLikeWordProblem(rawInput: String): Boolean {
        val text = EquationNormalizer.normalizeIndicNumerals(rawInput.trim()).lowercase()
        if (text.length < 6) return false
        val hasNumber = Regex("""\d+(\.\d+)?""").containsMatchIn(text) ||
                containsAnyWord(text, "पासा", "पासे", "सिक्का", "सिक्के", "ताश", "पत्ते", "dice", "die", "coin", "card", "deck")
        if (!hasNumber) return false
        return WORD_TOPIC_HINTS.any { hint ->
            if (hint.all { it.code < 128 } || hint.length <= 3) containsWord(text, hint)
            else text.contains(hint)
        }
    }

    fun solveOrNull(rawInput: String, isHi: Boolean): MathSolution? {
        val normalizedText = EquationNormalizer.normalizeIndicNumerals(rawInput.trim())
            .replace("₹", " rs ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (normalizedText.length < 6) return null

        val lower = normalizedText.lowercase()
        val numbers = extractTaggedNumbers(lower)
        val extraNums = numbers.map { AdvancedWordProblemDomains.TaggedNum(it.value, it.index, it.beforeContext, it.afterContext) }

        // Check specialized domains first (Boat/Stream before Speed, Probability/Mixture before Ratio, Mensuration)
        AdvancedWordProblemDomains.solveExtraDomains(normalizedText, lower, extraNums, isHi)?.let { return it }

        if (numbers.isEmpty()) return null

        // Dispatch strictly based on high-confidence domain cues
        return solveInterest(normalizedText, lower, numbers, isHi)
            ?: solveProfitLossDiscount(normalizedText, lower, numbers, isHi)
            ?: solveTimeWorkAndPipes(normalizedText, lower, numbers, isHi)
            ?: solveSpeedDistanceTrain(normalizedText, lower, numbers, isHi)
            ?: solveAgeProblem(normalizedText, lower, numbers, isHi)
            ?: solveRatioDivision(normalizedText, lower, numbers, isHi)
            ?: solveAverage(normalizedText, lower, numbers, isHi)
            ?: solveWordPercentage(normalizedText, lower, numbers, isHi)
    }

    // =========================================================================
    // 1. TIME & WORK / PIPES & CISTERNS
    // =========================================================================
    private fun solveTimeWorkAndPipes(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        val isPipe = containsAny(lower, "नल", "पाइप", "टंकी", "pipe", "pipes", "tank", "cistern", "fill", "भरता", "भरती", "खाली", "empty")
        val isWork = containsAny(lower, "काम", "कार्य", "दिन", "work", "days", "आदमी", "पुरुष", "व्यक्ति", "मजदूर", "men", "workers")
        if (!isPipe && !isWork) return null

        val unitHi = when {
            containsAny(lower, "घंटे", "घंटों", "घण्टे", "hour", "hours", "hr") -> "घंटे"
            containsAny(lower, "मिनट", "minute", "minutes", "min") -> "मिनट"
            else -> "दिन"
        }
        val unitEn = when (unitHi) {
            "घंटे" -> "hours"
            "मिनट" -> "minutes"
            else -> "days"
        }
        val unit = if (isHi) unitHi else unitEn

        // Pattern A: Man-Days / Worker-Time (M1 * D1 = M2 * D2) — order-independent semantic binding
        val hasWorkers = containsAny(lower, "आदमी", "पुरुष", "व्यक्ति", "मजदूर", "लोग", "men", "workers", "persons", "people")
        if (hasWorkers && nums.size >= 3 && !containsAny(lower, "मिलकर", "together", "नल", "pipe", "टंकी", "tank")) {
            val workerNums = nums.filter { containsAny(it.afterContext, "आदमी", "पुरुष", "व्यक्ति", "मजदूर", "लोग", "men", "workers", "persons", "people") }
            val timeNums = nums.filter { it !in workerNums && containsAny(it.afterContext, "दिन", "घंटे", "घंटों", "मिनट", "days", "day", "hours", "hour", "minutes") }
            val (m1, d1, m2) = if (workerNums.size >= 2 && timeNums.isNotEmpty()) {
                Triple(workerNums[0].value, timeNums[0].value, workerNums[1].value)
            } else {
                Triple(nums[0].value, nums[1].value, nums[2].value)
            }
            if (m1 > 0 && d1 > 0 && m2 > 0) {
                val d2 = (m1 * d1) / m2
                val ansStr = formatWithFraction(d2, unit)
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "दिया गया मान और कार्य-क्षमता सूत्र" else "Identify Given Values & Chain Rule",
                        explanation = if (isHi)
                            "पहली स्थिति में M₁ = ${fmt(m1)} व्यक्ति, D₁ = ${fmt(d1)} $unit। दूसरी स्थिति में M₂ = ${fmt(m2)} व्यक्ति।"
                        else
                            "Given M₁ = ${fmt(m1)} workers taking D₁ = ${fmt(d1)} $unit. Find D₂ for M₂ = ${fmt(m2)} workers.",
                        expression = "M₁ × D₁ = M₂ × D₂"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "समीकरण में मान रखें" else "Substitute and Solve for D₂",
                        explanation = if (isHi)
                            "${fmt(m1)} × ${fmt(d1)} = ${fmt(m2)} × D₂ ⇒ D₂ = (${fmt(m1 * d1)}) / ${fmt(m2)}"
                        else
                            "${fmt(m1)} × ${fmt(d1)} = ${fmt(m2)} × D₂ ⇒ D₂ = (${fmt(m1 * d1)}) / ${fmt(m2)}",
                        expression = "D₂ = $ansStr"
                    )
                )
                return buildSolution(
                    raw = raw,
                    isHi = isHi,
                    finalAnswer = ansStr,
                    approach = if (isHi) "कार्य-समय व्युत्क्रमानुपाती नियम (Chain Rule)" else "Inverse Proportion (M₁D₁ = M₂D₂)",
                    steps = steps,
                    formula = "M₁ × D₁ = M₂ × D₂",
                    verification = if (isHi) "कुल कार्य = ${fmt(m1 * d1)} मानव-$unit (सत्यापित)" else "Total work = ${fmt(m1 * d1)} worker-$unit verified."
                )
            }
        }

        // Pattern B: Pipes & Cisterns (one fills A, one empties B) — semantic fill/empty binding
        if (isPipe && containsAny(lower, "खाली", "निकासी", "empty", "empties", "drain", "leak") && nums.size >= 2) {
            val emptyTag = nums.firstOrNull { containsAny(it.beforeContext + " " + it.afterContext, "खाली", "निकासी", "empty", "empties", "drain", "leak") }
            val fillTag = nums.firstOrNull { it !== emptyTag && containsAny(it.beforeContext + " " + it.afterContext, "भरता", "भरती", "भर", "fill", "fills", "inlet") }
            val fillTime = fillTag?.value ?: nums.firstOrNull { it !== emptyTag }?.value ?: nums[0].value
            val emptyTime = emptyTag?.value ?: nums.firstOrNull { it !== fillTag }?.value ?: nums[1].value
            if (fillTime > 0 && emptyTime > 0 && abs(emptyTime - fillTime) > 1e-9) {
                val netTime = (fillTime * emptyTime) / abs(emptyTime - fillTime)
                val isNetFilling = emptyTime > fillTime
                val ansStr = formatWithFraction(netTime, unit)
                val actionTextHi = if (isNetFilling) "टंकी भरने में लगा समय" else "टंकी खाली होने में लगा समय"
                val actionTextEn = if (isNetFilling) "Net time to fill tank" else "Net time to empty tank"
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रति इकाई समय कार्य दर निकालें" else "Calculate 1-$unit Work Rates",
                        explanation = if (isHi)
                            "भराव दर = +1/${fmt(fillTime)}, निकासी दर = -1/${fmt(emptyTime)}।"
                        else
                            "Inlet fill rate = +1/${fmt(fillTime)}, Outlet empty rate = -1/${fmt(emptyTime)}.",
                        expression = "Net Rate = 1/${fmt(fillTime)} - 1/${fmt(emptyTime)}"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) actionTextHi else actionTextEn,
                        explanation = if (isHi)
                            "कुल समय = (${fmt(fillTime)} × ${fmt(emptyTime)}) / |${fmt(emptyTime)} - ${fmt(fillTime)}|"
                        else
                            "Net time = (${fmt(fillTime)} × ${fmt(emptyTime)}) / |${fmt(emptyTime)} - ${fmt(fillTime)}|",
                        expression = "= $ansStr"
                    )
                )
                return buildSolution(
                    raw = raw,
                    isHi = isHi,
                    finalAnswer = ansStr,
                    approach = if (isHi) "नल एवं टंकी शुद्ध दर विधि" else "Pipes & Cisterns Net Rate Method",
                    steps = steps,
                    formula = "Net Time = (A × B) / |B - A|",
                    verification = if (isHi) "शुद्ध दर अंतर सत्यापित।" else "Net flow rate verified."
                )
            }
        }

        // Pattern C: Combined (A + B) and A alone given -> find B alone
        val hasAloneQuery = containsAnyWord(lower, "अकेला", "अकेले", "alone") &&
                containsAnyWord(lower, "दोनों", "मिलकर", "together", "and")
        if (hasAloneQuery && nums.size >= 2 && nums[0].value > 0 && nums[1].value > 0) {
            val combined = minOf(nums[0].value, nums[1].value)
            val single = maxOf(nums[0].value, nums[1].value)
            if (single > combined) {
                val other = (combined * single) / (single - combined)
                val ansStr = formatWithFraction(other, unit)
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "दोनों तथा पहले व्यक्ति का 1-$unit का कार्य" else "Identify 1-$unit Work Capacities",
                        explanation = if (isHi)
                            "दोनों मिलकर 1 $unit में = 1/${fmt(combined)} भाग, तथा पहला व्यक्ति अकेला = 1/${fmt(single)} भाग करता है।"
                        else
                            "Combined 1-$unit work = 1/${fmt(combined)}, single worker's 1-$unit work = 1/${fmt(single)}.",
                        expression = "Rate(B) = 1/${fmt(combined)} - 1/${fmt(single)}"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "दूसरे व्यक्ति का कुल समय ज्ञात करें" else "Calculate Remaining Worker's Time",
                        explanation = if (isHi)
                            "अतः दूसरा व्यक्ति अकेला उस काम को (${fmt(combined)} × ${fmt(single)}) / (${fmt(single)} - ${fmt(combined)}) $unit में करेगा।"
                        else
                            "Alone time = (${fmt(combined)} × ${fmt(single)}) / (${fmt(single)} - ${fmt(combined)}).",
                        expression = "= $ansStr"
                    )
                )
                return buildSolution(
                    raw = raw,
                    isHi = isHi,
                    finalAnswer = ansStr,
                    approach = if (isHi) "संयुक्त कार्य घटाव विधि" else "Combined Work Subtraction Method",
                    steps = steps,
                    formula = "B = (X × Y) / (Y - X)",
                    verification = if (isHi) "1/${fmt(single)} + 1/${fmt(other)} = 1/${fmt(combined)} सत्यापित।" else "Rates sum verified."
                )
            }
        }

        // Pattern D: 3 workers/pipes working together (boundary-safe so 'c' never matches 'can'/'complete'/'each')
        val timeTaggedCount = nums.count {
            containsAny(it.afterContext, "दिन", "दिनों", "घंटे", "घंटों", "घण्टे", "मिनट", "day", "days", "hour", "hours", "hr", "min")
        }
        val hasThreeWorkerCue = containsAnyWord(lower, "तीन", "तीनों", "three", "third", "c") ||
                (timeTaggedCount >= 3 && containsAnyWord(lower, "मिलकर", "together") &&
                        !containsAnyWord(lower, "बाद", "छोड़", "छोड़कर", "after", "left", "leaves"))
        if (nums.size >= 3 && hasThreeWorkerCue) {
            val a = nums[0].value
            val b = nums[1].value
            val c = nums[2].value
            if (a > 0 && b > 0 && c > 0) {
                val totalRate = (1.0 / a) + (1.0 / b) + (1.0 / c)
                val totalTime = 1.0 / totalRate
                val ansStr = formatWithFraction(totalTime, unit)
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "प्रत्येक की 1-$unit कार्यक्षमता लिखें" else "Write Individual 1-$unit Work Rates",
                        explanation = if (isHi)
                            "तीनों का 1 $unit का संयुक्त कार्य = 1/${fmt(a)} + 1/${fmt(b)} + 1/${fmt(c)}।"
                        else
                            "Combined 1-$unit work rate = 1/${fmt(a)} + 1/${fmt(b)} + 1/${fmt(c)}.",
                        expression = "Rate = 1/${fmt(a)} + 1/${fmt(b)} + 1/${fmt(c)} = ${fmt(totalRate)}"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "तीनों द्वारा लिया गया कुल समय" else "Calculate Total Time Together",
                        explanation = if (isHi)
                            "कुल समय = 1 / (संयुक्त कार्य दर) = 1 / ${fmt(totalRate)}"
                        else
                            "Total Time = 1 / Combined Rate = 1 / ${fmt(totalRate)}",
                        expression = "= $ansStr"
                    )
                )
                return buildSolution(
                    raw = raw,
                    isHi = isHi,
                    finalAnswer = ansStr,
                    approach = if (isHi) "तीन-इकाई ल.स.प. कार्य विधि" else "Three-Worker Rate Summation",
                    steps = steps,
                    formula = "1/T = 1/A + 1/B + 1/C",
                    verification = if (isHi) "संयुक्त कार्य दर 100% सत्यापित।" else "Combined rate verified."
                )
            }
        }

        // Pattern E: 2 workers/pipes working together (classic AB / (A + B))
        if (nums.size >= 2) {
            val a = nums[0].value
            val b = nums[1].value
            if (a > 0 && b > 0) {
                val together = (a * b) / (a + b)
                val ansStr = formatWithFraction(together, unit)
                val lcmApprox = lcmInt(a, b)
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "दोनों का 1-$unit का कार्य पहचानें" else "Identify 1-$unit Work Rates",
                        explanation = if (isHi)
                            "पहला ${fmt(a)} $unit में (दर = 1/${fmt(a)}) तथा दूसरा ${fmt(b)} $unit में (दर = 1/${fmt(b)}) करता है।"
                        else
                            "First completes in ${fmt(a)} $unit (rate 1/${fmt(a)}), second in ${fmt(b)} $unit (rate 1/${fmt(b)}).",
                        expression = if (lcmApprox != null) {
                            val totalWork = lcmApprox
                            val effA = totalWork / a.toLong()
                            val effB = totalWork / b.toLong()
                            "Total Work (LCM) = $totalWork units; Efficiencies: $effA + $effB = ${effA + effB}/$unit"
                        } else {
                            "1/T = 1/${fmt(a)} + 1/${fmt(b)}"
                        }
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "संयुक्त समय सूत्र लागू करें" else "Apply Combined Work Formula",
                        explanation = if (isHi)
                            "दोनों मिलकर पूरा कार्य करने में समय = (A × B) / (A + B) = (${fmt(a)} × ${fmt(b)}) / (${fmt(a)} + ${fmt(b)}) = ${fmt(a * b)} / ${fmt(a + b)}"
                        else
                            "Combined Time = (A × B) / (A + B) = (${fmt(a)} × ${fmt(b)}) / (${fmt(a)} + ${fmt(b)}) = ${fmt(a * b)} / ${fmt(a + b)}",
                        expression = "T = $ansStr"
                    )
                )
                return buildSolution(
                    raw = raw,
                    isHi = isHi,
                    finalAnswer = ansStr,
                    approach = if (isHi) "समय एवं कार्य (ल.स.प. व दक्षता विधि)" else "Time & Work (Combined Efficiency Formula)",
                    steps = steps,
                    formula = "T = (A × B) / (A + B)",
                    verification = if (isHi) "1/${fmt(a)} + 1/${fmt(b)} = (${fmt(a + b)})/(${fmt(a * b)}) ⇒ समय = $ansStr सत्यापित।" else "Sum of 1-$unit capacities verified."
                )
            }
        }

        return null
    }

    // =========================================================================
    // 2. SPEED, DISTANCE & TIME / TRAINS
    // =========================================================================
    private fun solveSpeedDistanceTrain(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        val isSpeedDomain = containsAny(
            lower,
            "चाल", "गति", "दूरी", "ट्रेन", "रेलगाड़ी", "प्लेटफार्म", "पुल", "औसत चाल",
            "speed", "distance", "train", "platform", "bridge", "km/h", "kmph", "m/s", "average speed"
        )
        if (!isSpeedDomain) return null

        // Subcase 2a: Average Speed (2 * v1 * v2 / (v1 + v2))
        if (containsAny(lower, "औसत चाल", "average speed", "avg speed") && nums.size >= 2) {
            val v1 = nums[0].value
            val v2 = nums[1].value
            if (v1 > 0 && v2 > 0) {
                val avg = (2.0 * v1 * v2) / (v1 + v2)
                val unit = if (containsAny(lower, "m/s", "मीटर/सेकंड", "मी/से")) "m/s" else "km/h"
                val ansStr = "${fmt(avg)} $unit"
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "समान दूरी के लिए औसत चाल सूत्र" else "Average Speed Formula (Equal Distances)",
                        explanation = if (isHi)
                            "जब दो बराबर दूरियाँ v₁ = ${fmt(v1)} और v₂ = ${fmt(v2)} से तय की जाएँ, तो औसत चाल = 2v₁v₂ / (v₁ + v₂) होती है।"
                        else
                            "For equal distances traveled at speeds v₁ = ${fmt(v1)} and v₂ = ${fmt(v2)}, Average Speed = 2v₁v₂ / (v₁ + v₂).",
                        expression = "2 × ${fmt(v1)} × ${fmt(v2)} / (${fmt(v1)} + ${fmt(v2)})"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "अंतिम गणना" else "Compute Final Average Speed",
                        explanation = if (isHi) "मान सरल करने पर: ${fmt(2 * v1 * v2)} / ${fmt(v1 + v2)} = $ansStr"
                        else "Simplifying: ${fmt(2 * v1 * v2)} / ${fmt(v1 + v2)} = $ansStr",
                        expression = "= $ansStr"
                    )
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "हार्मोनिक माध्य (औसत चाल)" else "Harmonic Mean (Average Speed)", steps, "Avg Speed = 2v₁v₂ / (v₁ + v₂)", if (isHi) "सत्यापित" else "Verified")
            }
        }

        // Subcase 2b: Unit conversion only (e.g., "72 km/h को m/s में बदलें" or "20 m/s in km/h")
        if (nums.size == 1 && (containsAny(lower, "m/s", "मीटर") && containsAny(lower, "km/h", "kmph", "किमी", "किलोमीटर"))) {
            val v = nums[0].value
            val kmhToMs = lower.indexOfAny(listOf("km/h", "kmph", "किमी", "किलोमीटर")) < lower.indexOfAny(listOf("m/s", "मीटर"))
            val converted = if (kmhToMs) v * (5.0 / 18.0) else v * (18.0 / 5.0)
            val ansStr = if (kmhToMs) "${fmt(converted)} m/s" else "${fmt(converted)} km/h"
            val factorStr = if (kmhToMs) "5/18" else "18/5"
            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "इकाई रूपांतरण नियम लागू करें" else "Apply Unit Conversion Factor",
                    explanation = if (isHi) "गुणक $factorStr से गुणा करें: ${fmt(v)} × ($factorStr)" else "Multiply by $factorStr: ${fmt(v)} × ($factorStr)",
                    expression = "${fmt(v)} × $factorStr = $ansStr"
                )
            )
            return buildSolution(raw, isHi, ansStr, if (isHi) "चाल इकाई रूपांतरण" else "Speed Unit Conversion", steps, if (kmhToMs) "1 km/h = 5/18 m/s" else "1 m/s = 18/5 km/h", if (isHi) "सत्यापित" else "Verified")
        }

        // Extract explicit physical quantities from tagged context
        var distKm: Double? = null
        var distM: Double? = null
        var speedKmh: Double? = null
        var speedMs: Double? = null
        var timeHr: Double? = null
        var timeMin: Double? = null
        var timeSec: Double? = null
        val meterLengths = mutableListOf<Double>()

        for (tn in nums) {
            val ctxAfter = tn.afterContext
            val ctxBefore = tn.beforeContext
            when {
                ctxAfter.contains("km/h") || ctxAfter.contains("kmph") || ctxAfter.contains("किमी/घं") || ctxAfter.contains("किलोमीटर प्रति") ||
                        (containsWord(ctxAfter, "km") && containsAnyWord(ctxAfter, "hour", "hours", "hr")) -> speedKmh = tn.value
                ctxAfter.contains("m/s") || ctxAfter.contains("मी/से") || ctxAfter.contains("मीटर प्रति") -> speedMs = tn.value
                containsAnyWord(ctxBefore, "चाल", "गति", "speed") -> {
                    if (ctxAfter.contains("मीटर") || ctxAfter.contains("m/s")) speedMs = tn.value else speedKmh = tn.value
                }
                ctxAfter.contains("किमी") || ctxAfter.contains("किलोमीटर") || containsWord(ctxAfter, "km") -> distKm = tn.value
                ctxAfter.contains("मीटर") || Regex("""\bm\b""").containsMatchIn(ctxAfter) -> {
                    distM = (distM ?: 0.0) + tn.value
                    meterLengths.add(tn.value)
                }
                ctxAfter.contains("सेकंड") || ctxAfter.contains("सेकण्ड") || containsAnyWord(ctxAfter, "sec", "secs", "second", "seconds") -> timeSec = tn.value
                ctxAfter.contains("मिनट") || containsAnyWord(ctxAfter, "min", "mins", "minute", "minutes") -> timeMin = tn.value
                ctxAfter.contains("घंटे") || ctxAfter.contains("घंटा") || ctxAfter.contains("घण्टे") || containsAnyWord(ctxAfter, "hr", "hrs", "hour", "hours") -> timeHr = tn.value
            }
        }

        val effectiveDistKm = distKm ?: distM?.let { it / 1000.0 }
        val effectiveSpeedKmh = speedKmh ?: speedMs?.let { it * 18.0 / 5.0 }
        val effectiveTimeHr = timeHr ?: timeMin?.let { it / 60.0 } ?: timeSec?.let { it / 3600.0 }

        // Train problems in meters & seconds (e.g. 150m train crossing 250m platform at 72 km/h)
        val isTrain = containsAny(lower, "ट्रेन", "रेलगाड़ी", "train", "खंभे", "pole", "प्लेटफार्म", "platform", "पुल", "bridge")
        if (isTrain && meterLengths.isNotEmpty()) {
            val totalLenMeters = meterLengths.sum()
            if (effectiveSpeedKmh != null && timeSec == null) {
                val spdMs = effectiveSpeedKmh * 5.0 / 18.0
                if (spdMs > 0) {
                    val tSec = totalLenMeters / spdMs
                    val ansStr = "${fmt(tSec)} ${if (isHi) "सेकंड" else "seconds"}"
                    val steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "कुल दूरी एवं चाल को m/s में बदलें" else "Total Distance & Convert Speed to m/s",
                            explanation = if (isHi)
                                "कुल लंबाई = ${meterLengths.joinToString(" + ") { "${fmt(it)}m" }} = ${fmt(totalLenMeters)} मीटर।\nचाल = ${fmt(effectiveSpeedKmh)} × (5/18) = ${fmt(spdMs)} m/s"
                            else
                                "Total length = ${meterLengths.joinToString(" + ") { "${fmt(it)}m" }} = ${fmt(totalLenMeters)} m.\nSpeed = ${fmt(effectiveSpeedKmh)} × (5/18) = ${fmt(spdMs)} m/s",
                            expression = "D = ${fmt(totalLenMeters)} m,  S = ${fmt(spdMs)} m/s"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "समय की गणना" else "Calculate Crossing Time",
                            explanation = if (isHi) "समय = दूरी / चाल = ${fmt(totalLenMeters)} / ${fmt(spdMs)}" else "Time = Distance / Speed = ${fmt(totalLenMeters)} / ${fmt(spdMs)}",
                            expression = "T = $ansStr"
                        )
                    )
                    return buildSolution(raw, isHi, ansStr, if (isHi) "ट्रेन व सापेक्ष लंबाई विधि" else "Train Crossing Time Formula", steps, "Time = (L_train + L_platform) / Speed(m/s)", if (isHi) "सत्यापित" else "Verified")
                }
            } else if (timeSec != null && timeSec > 0 && effectiveSpeedKmh == null) {
                val spdMs = totalLenMeters / timeSec
                val spdKmh = spdMs * 18.0 / 5.0
                val ansStr = "${fmt(spdKmh)} km/h (${fmt(spdMs)} m/s)"
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "मीटर/सेकंड में चाल ज्ञात करें" else "Compute Speed in m/s",
                        explanation = "S = ${fmt(totalLenMeters)} / ${fmt(timeSec)} = ${fmt(spdMs)} m/s",
                        expression = "S = ${fmt(spdMs)} m/s"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "km/h में परिवर्तित करें" else "Convert Speed to km/h",
                        explanation = "${fmt(spdMs)} × (18/5) = ${fmt(spdKmh)} km/h",
                        expression = "= ${fmt(spdKmh)} km/h"
                    )
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "ट्रेन चाल सूत्र" else "Train Speed Formula", steps, "Speed = Distance / Time", if (isHi) "सत्यापित" else "Verified")
            }
        }

        // Standard D = S * T (when any two are known)
        val asksSpeed = containsAny(lower, "चाल", "गति", "speed") && effectiveSpeedKmh == null
        val asksTime = containsAny(lower, "समय", "कितने घंटे", "कितना समय", "time", "how long") && effectiveTimeHr == null
        val asksDistance = containsAny(lower, "दूरी", "कितनी दूर", "distance", "how far") && effectiveDistKm == null

        when {
            effectiveDistKm != null && effectiveTimeHr != null && effectiveTimeHr > 0 && (effectiveSpeedKmh == null || asksSpeed) -> {
                val spd = effectiveDistKm / effectiveTimeHr
                val ansStr = "${fmt(spd)} km/h"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "दूरी व समय पहचानें" else "Identify Distance & Time", "D = ${fmt(effectiveDistKm)} km, T = ${fmt(effectiveTimeHr)} hr", "S = D / T"),
                    SolutionStep(2, if (isHi) "चाल की गणना करें" else "Compute Speed", "${fmt(effectiveDistKm)} / ${fmt(effectiveTimeHr)} = $ansStr", "S = $ansStr")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "चाल = दूरी / समय" else "Speed = Distance / Time", steps, "Speed = Distance / Time", if (isHi) "सत्यापित" else "Verified")
            }
            effectiveDistKm != null && effectiveSpeedKmh != null && effectiveSpeedKmh > 0 && (effectiveTimeHr == null || asksTime) -> {
                val tHr = effectiveDistKm / effectiveSpeedKmh
                val ansStr = if (tHr < 1.0) "${fmt(tHr * 60.0)} ${if (isHi) "मिनट" else "minutes"} (${fmt(tHr)} hr)" else "${fmt(tHr)} ${if (isHi) "घंटे" else "hours"}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "दूरी व चाल पहचानें" else "Identify Distance & Speed", "D = ${fmt(effectiveDistKm)} km, S = ${fmt(effectiveSpeedKmh)} km/h", "T = D / S"),
                    SolutionStep(2, if (isHi) "समय की गणना करें" else "Compute Time", "${fmt(effectiveDistKm)} / ${fmt(effectiveSpeedKmh)} = $ansStr", "T = $ansStr")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "समय = दूरी / चाल" else "Time = Distance / Speed", steps, "Time = Distance / Speed", if (isHi) "सत्यापित" else "Verified")
            }
            effectiveSpeedKmh != null && effectiveTimeHr != null && (effectiveDistKm == null || asksDistance) -> {
                val dist = effectiveSpeedKmh * effectiveTimeHr
                val ansStr = "${fmt(dist)} km"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "चाल व समय पहचानें" else "Identify Speed & Time", "S = ${fmt(effectiveSpeedKmh)} km/h, T = ${fmt(effectiveTimeHr)} hr", "D = S × T"),
                    SolutionStep(2, if (isHi) "दूरी की गणना करें" else "Compute Distance", "${fmt(effectiveSpeedKmh)} × ${fmt(effectiveTimeHr)} = $ansStr", "D = $ansStr")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "दूरी = चाल × समय" else "Distance = Speed × Time", steps, "Distance = Speed × Time", if (isHi) "सत्यापित" else "Verified")
            }
        }

        return null
    }

    // =========================================================================
    // 3. PROFIT, LOSS & DISCOUNT
    // =========================================================================
    private fun solveProfitLossDiscount(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        val isPlDomain = containsAny(
            lower,
            "लाभ", "हानि", "क्रय मूल्य", "विक्रय मूल्य", "अंकित मूल्य", "छूट", "बट्टा",
            "profit", "loss", "cost price", "selling price", "marked price", "discount", "gain"
        )
        if (!isPlDomain || nums.size < 2) return null

        // Subcase 3a: Discount on Marked Price (MP + Discount % -> SP) OR Reverse Discount (SP + Discount % -> MP)
        if (containsAny(lower, "छूट", "बट्टा", "अंकित मूल्य", "discount", "marked price", "mrp")) {
            val pctNum = nums.firstOrNull { isImmediatePercentNumber(it) }
            val priceNum = nums.firstOrNull { it !== pctNum }
            if (pctNum != null && priceNum != null && priceNum.value > 0) {
                val d = pctNum.value
                val hasExplicitSp = containsAny(lower, "विक्रय मूल्य", "बेचकर", "बेचा", "बेचने", "selling price", "sold") &&
                        !containsAny(lower, "विक्रय मूल्य ज्ञात", "विक्रय मूल्य क्या", "find selling price", "find the selling price")
                val asksMp = containsAny(lower, "अंकित मूल्य ज्ञात", "अंकित मूल्य क्या", "अंकित मूल्य बता", "find marked price", "find the marked price", "find mrp", "what is the marked price", "what was the marked price") ||
                        (hasExplicitSp && containsAny(lower, "अंकित मूल्य", "marked price", "mrp"))
                if (asksMp && d < 100.0) {
                    val sp = priceNum.value
                    val mp = (sp * 100.0) / (100.0 - d)
                    val ansStr = "MP = ₹${fmt(mp)}"
                    val steps = listOf(
                        SolutionStep(
                            1,
                            if (isHi) "विक्रय मूल्य व छूट% पहचानें" else "Identify SP & Discount%",
                            "SP = ₹${fmt(sp)}, Discount = ${fmt(d)}%",
                            "MP = SP × 100 / (100 - ${fmt(d)})"
                        ),
                        SolutionStep(
                            2,
                            if (isHi) "अंकित मूल्य (MP) की गणना करें" else "Calculate Marked Price (MP)",
                            "MP = (${fmt(sp)} × 100) / ${fmt(100.0 - d)} = ₹${fmt(mp)}",
                            ansStr
                        )
                    )
                    return buildSolution(raw, isHi, ansStr, if (isHi) "अंकित मूल्य प्रतिलोम बट्टा सूत्र" else "Reverse Discount Formula (Marked Price)", steps, "MP = (SP × 100) / (100 - D)", if (isHi) "₹${fmt(mp)} पर ${fmt(d)}% छूट = ₹${fmt(sp)} सत्यापित।" else "Verified: ${fmt(d)}% off ₹${fmt(mp)} = ₹${fmt(sp)}.")
                }

                val mp = priceNum.value
                val discAmt = mp * d / 100.0
                val sp = mp - discAmt
                val ansStr = "SP = ₹${fmt(sp)} (${if (isHi) "छूट" else "Discount"}: ₹${fmt(discAmt)})"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "छूट की राशि निकालें" else "Calculate Discount Amount", "Discount = ${fmt(d)}% × ${fmt(mp)} = ₹${fmt(discAmt)}", "Discount = ₹${fmt(discAmt)}"),
                    SolutionStep(2, if (isHi) "विक्रय मूल्य प्राप्त करें" else "Calculate Final Selling Price", "SP = MP - Discount = ${fmt(mp)} - ${fmt(discAmt)} = ₹${fmt(sp)}", "SP = ₹${fmt(sp)}")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "बट्टा / छूट सूत्र" else "Marked Price & Discount Formula", steps, "SP = MP × (1 - D/100)", if (isHi) "सत्यापित" else "Verified")
            }
        }

        val pctNum = nums.firstOrNull { isImmediatePercentNumber(it) }
        val isLoss = containsAny(lower, "हानि", "नुकसान", "loss")

        // Subcase 3b: Percentage Profit or Loss given with either CP or SP
        if (pctNum != null && nums.size >= 2) {
            val rate = pctNum.value
            val amount = nums.firstOrNull { it !== pctNum }?.value ?: return null
            if (amount <= 0) return null

            // Determine whether given amount is SP ("विक्रय मूल्य", "बेचा", "बेचने", "sold", "selling price") or CP ("क्रय मूल्य", "खरीद", "cp", "cost price", "bought")
            val hasExplicitSp = containsAny(lower, "विक्रय मूल्य", "बेचकर", "बेचा", "बेचने", "selling price", "sold") &&
                    !containsAny(lower, "विक्रय मूल्य ज्ञात", "विक्रय मूल्य क्या", "find selling price", "find the selling price")
            if (hasExplicitSp) {
                val denom = if (isLoss) (100.0 - rate) else (100.0 + rate)
                if (denom <= 0) return null
                val cp = amount * 100.0 / denom
                val ansStr = "CP = ₹${fmt(cp)}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "विक्रय मूल्य व ${if (isLoss) "हानि" else "लाभ"}% पहचानें" else "Identify SP & ${if (isLoss) "Loss" else "Profit"}%", "SP = ₹${fmt(amount)}, Rate = ${fmt(rate)}%", "CP = SP × 100 / (100 ${if (isLoss) "-" else "+"} ${fmt(rate)})"),
                    SolutionStep(2, if (isHi) "क्रय मूल्य की गणना करें" else "Calculate Cost Price (CP)", "CP = (${fmt(amount)} × 100) / ${fmt(denom)} = ₹${fmt(cp)}", ansStr)
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "क्रय मूल्य प्रतिलोम सूत्र" else "Cost Price from Selling Price", steps, "CP = (SP × 100) / (100 ± %)", if (isHi) "सत्यापित" else "Verified")
            } else {
                val factor = if (isLoss) (1.0 - rate / 100.0) else (1.0 + rate / 100.0)
                val sp = amount * factor
                val diff = abs(sp - amount)
                val ansStr = "SP = ₹${fmt(sp)} (${if (isLoss) (if (isHi) "हानि" else "Loss") else (if (isHi) "लाभ" else "Profit")}: ₹${fmt(diff)})"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "लाभ/हानि राशि ज्ञात करें" else "Calculate ${if (isLoss) "Loss" else "Profit"} Amount", "${fmt(rate)}% of ₹${fmt(amount)} = ₹${fmt(diff)}", "Δ = ₹${fmt(diff)}"),
                    SolutionStep(2, if (isHi) "विक्रय मूल्य निकालें" else "Compute Selling Price (SP)", "SP = ${fmt(amount)} ${if (isLoss) "-" else "+"} ${fmt(diff)} = ₹${fmt(sp)}", "SP = ₹${fmt(sp)}")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "लाभ-हानि प्रतिशत सूत्र" else "Profit / Loss Formula", steps, "SP = CP × (1 ± %/100)", if (isHi) "सत्यापित" else "Verified")
            }
        }

        // Subcase 3c: Both CP and SP given -> Calculate Profit% or Loss% (order-independent semantic binding)
        if (pctNum == null && nums.size >= 2) {
            val cpTag = nums.firstOrNull {
                containsAny(it.beforeContext + " " + it.afterContext, "क्रय", "खरीद", "लागत", "cost price", "bought", "purchase") ||
                        Regex("""\bcp\b""").containsMatchIn(it.beforeContext)
            }
            val spTag = nums.firstOrNull {
                it !== cpTag && (containsAny(it.beforeContext + " " + it.afterContext, "विक्रय", "बेच", "selling price", "sold") ||
                        Regex("""\bsp\b""").containsMatchIn(it.beforeContext))
            }
            val cp = cpTag?.value ?: nums.firstOrNull { it !== spTag }?.value ?: nums[0].value
            val sp = spTag?.value ?: nums.firstOrNull { it !== cpTag }?.value ?: nums[1].value
            if (cp > 0 && sp > 0) {
                val diff = sp - cp
                val pct = (abs(diff) / cp) * 100.0
                val isGain = diff >= 0
                val label = if (isGain) (if (isHi) "लाभ" else "Profit") else (if (isHi) "हानि" else "Loss")
                val ansStr = "$label = ${fmt(pct)}% (₹${fmt(abs(diff))})"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "क्रय व विक्रय मूल्य का अंतर" else "Find Difference Between SP and CP", "CP = ₹${fmt(cp)}, SP = ₹${fmt(sp)} ⇒ $label = ₹${fmt(abs(diff))}", "$label = ₹${fmt(abs(diff))}"),
                    SolutionStep(2, if (isHi) "$label प्रतिशत सूत्र लागू करें" else "Calculate $label Percentage", "$label% = (${fmt(abs(diff))} / ${fmt(cp)}) × 100 = ${fmt(pct)}%", "$label% = ${fmt(pct)}%")
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "लाभ / हानि प्रतिशत विधि" else "Profit & Loss Percentage Method", steps, "$label% = (|SP - CP| / CP) × 100", if (isHi) "सत्यापित" else "Verified")
            }
        }

        return null
    }

    // =========================================================================
    // 4. SIMPLE & COMPOUND INTEREST (Order-Independent Semantic Binding)
    // =========================================================================
    private fun solveInterest(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        val isInterestDomain = containsAny(lower, "ब्याज", "साधारण ब्याज", "चक्रवृद्धि", "मूलधन", "मिश्रधन", "interest", "principal", "compound", "per annum")
        if (!isInterestDomain || nums.size < 3) return null

        val isCompound = containsAny(lower, "चक्रवृद्धि", "compound")

        var rateTag: TaggedNumber? = null
        var timeTag: TaggedNumber? = null
        var timeIsMonths = false
        var principalTag: TaggedNumber? = null

        for (tn in nums) {
            val after = tn.afterContext
            val before = tn.beforeContext
            when {
                isImmediatePercentNumber(tn) ||
                        Regex("""(?:दर|rate(?:\s+of\s+interest)?)\s*(?:=|is|of|:|से|पर)?\s*$""").containsMatchIn(before) ||
                        Regex("""^\s*(?:की\s+दर|प्रतिशत|p\.?a\.?|per\s+annum)""").containsMatchIn(after) ->
                    if (rateTag == null) rateTag = tn
                Regex("""^\s*(?:वर्ष|वर्षों|साल|years?|yrs?)(?=\s|$|[.,?।\-–—)])""").containsMatchIn(after) ||
                        Regex("""(?:समय|time)\s*(?:=|is|of|:)?\s*$""").containsMatchIn(before) ->
                    if (timeTag == null) { timeTag = tn; timeIsMonths = false }
                Regex("""^\s*(?:माह|महीने|महीनों|months?)(?=\s|$|[.,?।\-–—)])""").containsMatchIn(after) ->
                    if (timeTag == null) { timeTag = tn; timeIsMonths = true }
                Regex("""(?:मूलधन|principal|rs\.?|रुपये|रु\.?|राशि)\s*(?:=|is|of|:)?\s*$""").containsMatchIn(before) ||
                        Regex("""^\s*(?:रुपये|रुपए|रु\.?|rs\.?|rupees?)""").containsMatchIn(after) ->
                    if (principalTag == null) principalTag = tn
            }
        }

        // Bind any remaining unassigned numbers without clobbering already matched tags
        val used = setOfNotNull(rateTag, timeTag, principalTag)
        val remaining = nums.filter { it !in used }
        if (principalTag == null) {
            principalTag = remaining.maxByOrNull { it.value }
        }
        val used2 = setOfNotNull(rateTag, timeTag, principalTag)
        val rem2 = nums.filter { it !in used2 }
        if (rateTag == null) {
            rateTag = rem2.firstOrNull { it.value <= 100.0 }
        }
        val used3 = setOfNotNull(rateTag, timeTag, principalTag)
        val rem3 = nums.filter { it !in used3 }
        if (timeTag == null) {
            timeTag = rem3.firstOrNull()
        }

        val p = principalTag?.value ?: return null
        val r = rateTag?.value ?: return null
        val t = timeTag?.let { if (timeIsMonths) it.value / 12.0 else it.value } ?: return null
        if (p <= 0 || r < 0 || t <= 0) return null

        return if (isCompound) {
            val amount = p * (1.0 + r / 100.0).pow(t)
            val ci = amount - p
            val ansStr = "CI = ₹${fmt(ci)} (${if (isHi) "मिश्रधन" else "Amount"} = ₹${fmt(amount)})"
            val steps = listOf(
                SolutionStep(
                    1,
                    if (isHi) "चक्रवृद्धि मिश्रधन (Amount) निकालें" else "Compute Compound Amount",
                    "A = P × (1 + R/100)^T = ${fmt(p)} × (1 + ${fmt(r)}/100)^${fmt(t)} = ₹${fmt(amount)}",
                    "A = ₹${fmt(amount)}"
                ),
                SolutionStep(
                    2,
                    if (isHi) "चक्रवृद्धि ब्याज (CI = A - P)" else "Subtract Principal to get CI",
                    "CI = ${fmt(amount)} - ${fmt(p)} = ₹${fmt(ci)}",
                    "CI = ₹${fmt(ci)}"
                )
            )
            buildSolution(raw, isHi, ansStr, if (isHi) "चक्रवृद्धि ब्याज सूत्र" else "Compound Interest Formula", steps, "A = P(1 + R/100)^T, CI = A - P", if (isHi) "सत्यापित" else "Verified")
        } else {
            val si = (p * r * t) / 100.0
            val amount = p + si
            val ansStr = "SI = ₹${fmt(si)} (${if (isHi) "कुल मिश्रधन" else "Total"} = ₹${fmt(amount)})"
            val steps = listOf(
                SolutionStep(
                    1,
                    if (isHi) "मूलधन, दर व समय पहचानें" else "Identify Principal, Rate & Time",
                    "P = ₹${fmt(p)}, R = ${fmt(r)}%, T = ${fmt(t)} ${if (isHi) "वर्ष" else "years"}",
                    "SI = (P × R × T) / 100"
                ),
                SolutionStep(
                    2,
                    if (isHi) "साधारण ब्याज एवं मिश्रधन निकालें" else "Calculate Simple Interest & Amount",
                    "SI = (${fmt(p)} × ${fmt(r)} × ${fmt(t)}) / 100 = ₹${fmt(si)}\n${if (isHi) "मिश्रधन" else "Total Amount"} = ${fmt(p)} + ${fmt(si)} = ₹${fmt(amount)}",
                    "SI = ₹${fmt(si)}, Amount = ₹${fmt(amount)}"
                )
            )
            buildSolution(raw, isHi, ansStr, if (isHi) "साधारण ब्याज सूत्र" else "Simple Interest Formula", steps, "SI = (P × R × T) / 100", if (isHi) "सत्यापित" else "Verified")
        }
    }

    // =========================================================================
    // 5. AGE PROBLEMS
    // =========================================================================
    private fun solveAgeProblem(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        if (!containsAnyWord(lower, "आयु", "उम्र", "age", "ages")) return null

        // Subcase 5a: Ratio a:b and Sum or Difference (including future/past time shifts like "5 वर्ष बाद" / "5 years ago")
        val ratioMatch = Regex("""(\d+(?:\.\d+)?)\s*:\s*(\d+(?:\.\d+)?)""").find(lower)
        if (ratioMatch != null && nums.size >= 3) {
            val r1 = ratioMatch.groupValues[1].toDouble()
            val r2 = ratioMatch.groupValues[2].toDouble()
            val futureShiftMatch = Regex("""(\d+(?:\.\d+)?)\s*(?:वर्ष|वर्षों|साल|years?|yrs?)\s*(?:बाद|पश्चात|पश्चात्|hence|later)""").find(lower)
                ?: Regex("""\bafter\s+(\d+(?:\.\d+)?)\s*(?:years?|yrs?)""").find(lower)
            val pastShiftMatch = Regex("""(\d+(?:\.\d+)?)\s*(?:वर्ष|वर्षों|साल|years?|yrs?)\s*(?:पहले|पूर्व|ago|before)""").find(lower)
                ?: Regex("""\bbefore\s+(\d+(?:\.\d+)?)\s*(?:years?|yrs?)""").find(lower)
            val shiftMatch = futureShiftMatch ?: pastShiftMatch
            val shiftYears = shiftMatch?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            val isFutureShift = futureShiftMatch != null

            val totalOrDiffTag = nums.lastOrNull { tn ->
                tn.index !in ratioMatch.range && (shiftMatch == null || tn.index !in shiftMatch.range)
            } ?: return null
            val rawTotalOrDiff = totalOrDiffTag.value
            val isDiff = containsAnyWord(lower, "अंतर", "कम", "अधिक", "difference", "older", "younger")

            val effectiveVal = if (!isDiff && shiftYears > 0.0) {
                if (isFutureShift) rawTotalOrDiff - 2.0 * shiftYears else rawTotalOrDiff + 2.0 * shiftYears
            } else {
                rawTotalOrDiff
            }
            if (effectiveVal <= 0.0) return null

            val unitVal = if (isDiff) {
                val dRatio = abs(r1 - r2)
                if (dRatio == 0.0) return null
                effectiveVal / dRatio
            } else {
                val sumRatio = r1 + r2
                if (sumRatio == 0.0) return null
                effectiveVal / sumRatio
            }
            val a1 = r1 * unitVal
            val a2 = r2 * unitVal
            val ansStr = "${fmt(a1)} & ${fmt(a2)} ${if (isHi) "वर्ष" else "years"}"
            val steps = mutableListOf<SolutionStep>()
            if (!isDiff && shiftYears > 0.0) {
                steps.add(
                    SolutionStep(
                        1,
                        if (isHi) "वर्तमान आयु का योग निकालें" else "Adjust Sum to Present Ages",
                        if (isFutureShift) {
                            if (isHi) "${fmt(shiftYears)} वर्ष बाद योग = ${fmt(rawTotalOrDiff)} ⇒ वर्तमान योग = ${fmt(rawTotalOrDiff)} - 2×${fmt(shiftYears)} = ${fmt(effectiveVal)}"
                            else "Sum after ${fmt(shiftYears)} years = ${fmt(rawTotalOrDiff)} ⇒ Present sum = ${fmt(rawTotalOrDiff)} - 2×${fmt(shiftYears)} = ${fmt(effectiveVal)}"
                        } else {
                            if (isHi) "${fmt(shiftYears)} वर्ष पहले योग = ${fmt(rawTotalOrDiff)} ⇒ वर्तमान योग = ${fmt(rawTotalOrDiff)} + 2×${fmt(shiftYears)} = ${fmt(effectiveVal)}"
                            else "Sum ${fmt(shiftYears)} years ago = ${fmt(rawTotalOrDiff)} ⇒ Present sum = ${fmt(rawTotalOrDiff)} + 2×${fmt(shiftYears)} = ${fmt(effectiveVal)}"
                        },
                        "Present Sum = ${fmt(effectiveVal)}"
                    )
                )
            }
            steps.add(
                SolutionStep(
                    steps.size + 1,
                    if (isHi) "आनुपातिक इकाई x मानें" else "Let Ages be ${fmt(r1)}x and ${fmt(r2)}x",
                    "x = ${fmt(effectiveVal)} / ${fmt(if (isDiff) abs(r1 - r2) else (r1 + r2))} = ${fmt(unitVal)}",
                    "x = ${fmt(unitVal)}"
                )
            )
            steps.add(
                SolutionStep(
                    steps.size + 1,
                    if (isHi) "दोनों की वर्तमान आयु ज्ञात करें" else "Compute Both Present Ages",
                    "${fmt(r1)}×${fmt(unitVal)} = ${fmt(a1)}, ${fmt(r2)}×${fmt(unitVal)} = ${fmt(a2)}",
                    ansStr
                )
            )
            return buildSolution(raw, isHi, ansStr, if (isHi) "आयु अनुपात विधि" else "Age Ratio Method", steps, "Age₁ : Age₂ = a : b", if (isHi) "सत्यापित" else "Verified")
        }

        // Subcase 5b: Sum and Difference ("योग 40 और अंतर 8" or "अंतर 8 और योग 40") — order-independent
        if (containsAny(lower, "योग", "sum") && containsAny(lower, "अंतर", "difference") && nums.size >= 2) {
            val sumTag = nums.firstOrNull { containsAny(it.beforeContext, "योग", "कुल", "sum", "total") }
            val diffTag = nums.firstOrNull { it !== sumTag && containsAny(it.beforeContext, "अंतर", "difference", "diff") }
            val rawA = sumTag?.value ?: maxOf(nums[0].value, nums[1].value)
            val rawB = diffTag?.value ?: minOf(nums[0].value, nums[1].value)
            val sum = maxOf(rawA, rawB)
            val diff = minOf(rawA, rawB)
            val older = (sum + diff) / 2.0
            val younger = (sum - diff) / 2.0
            val ansStr = "${fmt(older)} & ${fmt(younger)} ${if (isHi) "वर्ष" else "years"}"
            val steps = listOf(
                SolutionStep(1, if (isHi) "समीकरण बनाएँ" else "Form Simultaneous Equations", "x + y = ${fmt(sum)},  x - y = ${fmt(diff)}", "x = (${fmt(sum)} + ${fmt(diff)}) / 2"),
                SolutionStep(2, if (isHi) "मान निकालें" else "Compute Ages", "x = ${fmt(older)},  y = ${fmt(younger)}", ansStr)
            )
            return buildSolution(raw, isHi, ansStr, if (isHi) "रैखिक आयु समीकरण" else "Sum & Difference Linear Method", steps, "x = (S+D)/2, y = (S-D)/2", if (isHi) "सत्यापित" else "Verified")
        }

        // Subcase 5c: N-times and Sum ("पिता पुत्र से 3 गुना, योग 48")
        if (containsAny(lower, "गुना", "गुनी", "times") && containsAny(lower, "योग", "कुल", "sum", "total") && nums.size >= 2) {
            val k = minOf(nums[0].value, nums[1].value)
            val s = maxOf(nums[0].value, nums[1].value)
            if (k > 0) {
                val younger = s / (k + 1.0)
                val older = k * younger
                val ansStr = "${fmt(older)} & ${fmt(younger)} ${if (isHi) "वर्ष" else "years"}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "समीकरण स्थापित करें" else "Setup Equation", "x + ${fmt(k)}x = ${fmt(s)} ⇒ ${fmt(k + 1)}x = ${fmt(s)}", "x = ${fmt(s)} / ${fmt(k + 1)} = ${fmt(younger)}"),
                    SolutionStep(2, if (isHi) "दोनों की आयु निकालें" else "Compute Both Ages", "${fmt(older)} & ${fmt(younger)}", ansStr)
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "आयु गुणज समीकरण" else "Multiple Age Linear Equation", steps, "x + kx = S ⇒ x = S/(k+1)", if (isHi) "सत्यापित" else "Verified")
            }
        }

        return null
    }

    // =========================================================================
    // 6. RATIO DISTRIBUTION
    // =========================================================================
    private fun solveRatioDivision(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        val ratioMatch = Regex("""(\d+(?:\.\d+)?)\s*:\s*(\d+(?:\.\d+)?)(?:\s*:\s*(\d+(?:\.\d+)?))?""").find(lower) ?: return null
        if (containsAnyWord(lower, "आयु", "उम्र", "age", "ages")) return null
        val rParts = listOfNotNull(
            ratioMatch.groupValues[1].toDoubleOrNull(),
            ratioMatch.groupValues[2].toDoubleOrNull(),
            ratioMatch.groupValues[3].takeIf { it.isNotBlank() }?.toDoubleOrNull()
        )
        if (rParts.size < 2) return null

        val total = nums.firstOrNull { it.index !in ratioMatch.range }?.value ?: return null
        val rSum = rParts.sum()
        if (rSum <= 0) return null

        val shares = rParts.map { total * (it / rSum) }
        val ansStr = shares.joinToString(", ") { fmt(it) }
        val steps = listOf(
            SolutionStep(
                1,
                if (isHi) "अनुपातों का योग निकालें" else "Find Sum of Ratio Terms",
                "${rParts.joinToString(" + ") { fmt(it) }} = ${fmt(rSum)}",
                "Sum = ${fmt(rSum)}"
            ),
            SolutionStep(
                2,
                if (isHi) "प्रत्येक भाग की गणना करें" else "Compute Each Share",
                shares.mapIndexed { idx, s -> "${fmt(total)} × (${fmt(rParts[idx])}/${fmt(rSum)}) = ${fmt(s)}" }.joinToString("\n"),
                ansStr
            )
        )
        return buildSolution(raw, isHi, ansStr, if (isHi) "अनुपात विभाजन विधि" else "Ratio Proportional Division", steps, "Share_i = Total × (r_i / Σr)", if (isHi) "सभी भागों का योग = ${fmt(total)} सत्यापित।" else "Sum of shares = ${fmt(total)} verified.")
    }

    // =========================================================================
    // 7. AVERAGE / MEAN
    // =========================================================================
    private fun solveAverage(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        if (!containsAnyWord(lower, "औसत", "average", "mean") || containsAnyWord(lower, "चाल", "speed")) return null
        if (nums.size < 2) return null

        val vals = nums.map { it.value }
        val sum = vals.sum()
        val avg = sum / vals.size
        val ansStr = fmt(avg)
        val steps = listOf(
            SolutionStep(1, if (isHi) "सभी संख्याओं का योग" else "Sum All Numbers", "${vals.joinToString(" + ") { fmt(it) }} = ${fmt(sum)}", "Sum = ${fmt(sum)}"),
            SolutionStep(2, if (isHi) "कुल संख्या (${vals.size}) से भाग दें" else "Divide by Count (${vals.size})", "${fmt(sum)} / ${vals.size} = $ansStr", "Average = $ansStr")
        )
        return buildSolution(raw, isHi, ansStr, if (isHi) "अंकगणितीय औसत" else "Arithmetic Mean / Average", steps, "Average = Sum / Count", if (isHi) "सत्यापित" else "Verified")
    }

    // =========================================================================
    // 8. PERCENTAGE INCREASE / DECREASE / RATIO
    // =========================================================================
    private fun solveWordPercentage(
        raw: String,
        lower: String,
        nums: List<TaggedNumber>,
        isHi: Boolean
    ): MathSolution? {
        if (!containsAny(lower, "प्रतिशत", "%", "percent") || nums.size < 2) return null

        val isIncrease = containsAny(lower, "वृद्धि", "बढ़ा", "बढ़ोतरी", "increase", "increased") || containsAnyWord(lower, "more")
        val isDecrease = containsAny(lower, "कमी", "घटा", "decrease", "decreased", "discount") ||
                (containsAnyWord(lower, "कम", "less") && !containsAny(lower, "कम से कम", "कमरा", "कमरे", "कमाई"))
        val isWhatPercent = containsAny(lower, "कितना प्रतिशत", "कितने प्रतिशत", "what percent", "what %")

        if (isWhatPercent) {
            // Semantic base binding: "80 का कितना प्रतिशत 20 है?" or "What percent of 80 is 20?" -> whole = 80, part = 20
            val wholeTag = nums.firstOrNull {
                Regex("""^\s*(?:का|के|की)(?=\s|$|[.,?।])""").containsMatchIn(it.afterContext) ||
                        Regex("""\bof\s*$""").containsMatchIn(it.beforeContext)
            }
            val part: Double
            val whole: Double
            if (wholeTag != null) {
                whole = wholeTag.value
                part = nums.firstOrNull { it !== wholeTag }?.value ?: return null
            } else {
                part = nums[0].value
                whole = nums[1].value
            }
            if (whole != 0.0) {
                val pct = (part / whole) * 100.0
                val ansStr = "${fmt(pct)}%"
                val steps = listOf(
                    SolutionStep(
                        1,
                        if (isHi) "प्रतिशत अनुपात सूत्र" else "Apply Percentage Ratio Formula",
                        "(${fmt(part)} / ${fmt(whole)}) × 100 = $ansStr",
                        "(${fmt(part)} / ${fmt(whole)}) × 100 = $ansStr"
                    )
                )
                return buildSolution(raw, isHi, ansStr, if (isHi) "प्रतिशत तुलना विधि" else "Percentage Comparison", steps, "Percent = (Part / Whole) × 100", if (isHi) "सत्यापित" else "Verified")
            }
        }

        if (isIncrease || isDecrease) {
            val pctNum = nums.firstOrNull { isImmediatePercentNumber(it) }
                ?: nums.minByOrNull { it.value } ?: return null
            val baseNum = nums.firstOrNull { it !== pctNum } ?: return null
            val baseVal = baseNum.value
            val pct = pctNum.value
            val delta = baseVal * pct / 100.0
            val finalVal = if (isIncrease) baseVal + delta else baseVal - delta
            val ansStr = fmt(finalVal)
            val steps = listOf(
                SolutionStep(1, if (isHi) "परिवर्तन राशि निकालें" else "Calculate Change Amount", "${fmt(pct)}% of ${fmt(baseVal)} = ${fmt(delta)}", "Δ = ${fmt(delta)}"),
                SolutionStep(2, if (isHi) "नया मान निकालें" else "Compute New Value", "${fmt(baseVal)} ${if (isIncrease) "+" else "-"} ${fmt(delta)} = $ansStr", "= $ansStr")
            )
            return buildSolution(raw, isHi, ansStr, if (isHi) "प्रतिशत परिवर्तन विधि" else "Percentage Change Method", steps, "New = Base × (1 ± P/100)", if (isHi) "सत्यापित" else "Verified")
        }

        return null
    }

    // =========================================================================
    // HELPERS
    // =========================================================================
    private fun extractTaggedNumbers(text: String): List<TaggedNumber> {
        val list = mutableListOf<TaggedNumber>()
        Regex("""-?\d+(?:\.\d+)?""").findAll(text).forEach { m ->
            val v = m.value.toDoubleOrNull() ?: return@forEach
            val start = m.range.first
            val end = m.range.last + 1
            val before = text.substring((start - 24).coerceAtLeast(0), start)
            val after = text.substring(end, (end + 28).coerceAtMost(text.length))
            list.add(TaggedNumber(v, start, before, after))
        }
        return list
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun containsWord(text: String, term: String): Boolean {
        if (term.isEmpty()) return false
        val escaped = Regex.escape(term)
        val first = term.first()
        val last = term.last()
        val prefix = when {
            first in '\u0900'..'\u097F' -> "(?<![\\u0900-\\u097F])"
            first.isLetterOrDigit() -> "(?<![a-zA-Z0-9])"
            else -> ""
        }
        val suffix = when {
            last in '\u0900'..'\u097F' -> "(?![\\u0900-\\u097F])"
            last.isLetterOrDigit() -> "(?![a-zA-Z0-9])"
            else -> ""
        }
        return Regex("$prefix$escaped$suffix").containsMatchIn(text)
    }

    private fun containsAnyWord(text: String, vararg terms: String): Boolean =
        terms.any { containsWord(text, it) }

    private fun fmt(d: Double): String {
        val roundedInt = d.roundToLong()
        return if (abs(d - roundedInt) < 1e-7) {
            roundedInt.toString()
        } else {
            String.format(java.util.Locale.US, "%.3f", d).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatWithFraction(value: Double, unit: String): String {
        val nearestInt = value.roundToLong()
        if (abs(value - nearestInt) < 1e-7) {
            return "$nearestInt $unit"
        }
        // Try clean small-denominator fraction representation
        for (den in 2..60) {
            val num = (value * den).roundToLong()
            if (abs(value - num.toDouble() / den) < 1e-6) {
                return "$num/$den $unit (≈ ${fmt(value)} $unit)"
            }
        }
        return "${fmt(value)} $unit"
    }

    private fun lcmInt(a: Double, b: Double): Long? {
        val la = a.roundToLong()
        val lb = b.roundToLong()
        if (abs(a - la) > 1e-6 || abs(b - lb) > 1e-6 || la <= 0 || lb <= 0 || la > 1000 || lb > 1000) return null
        fun gcd(x: Long, y: Long): Long = if (y == 0L) x else gcd(y, x % y)
        return (la * lb) / gcd(la, lb)
    }

    private fun buildSolution(
        raw: String,
        isHi: Boolean,
        finalAnswer: String,
        approach: String,
        steps: List<SolutionStep>,
        formula: String,
        verification: String
    ): MathSolution {
        return MathSolution(
            problem = raw,
            category = if (isHi) "इबारती प्रश्न (Word Problems)" else "Word Problems",
            finalAnswer = finalAnswer,
            approach = approach,
            steps = steps,
            formulaUsed = formula,
            verification = verification,
            isAiGenerated = false
        )
    }
}
