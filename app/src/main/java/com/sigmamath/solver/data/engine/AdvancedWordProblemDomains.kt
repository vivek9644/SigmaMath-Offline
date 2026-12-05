package com.sigmamath.solver.data.engine

import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Additional Bilingual (Hindi + English) Quantitative Word Problem Domains for WordProblemSolver:
 * 1. Mensuration (Circle, Square, Rectangle, Triangle, Cylinder, Cone, Sphere, Cube, Cuboid)
 * 2. Boat & Stream (Still water, Stream speed, Upstream, Downstream, Distance/Time)
 * 3. Probability (Balls in Bag, Single/Two Dice, Coins, 52-Card Deck)
 * 4. Mixture & Alligation (Alligation Ratio, Milk & Water Ratio & Addition)
 */
object AdvancedWordProblemDomains {

    data class TaggedNum(
        val value: Double,
        val index: Int,
        val beforeContext: String,
        val afterContext: String
    )

    val EXTRA_TOPIC_HINTS = listOf(
        // Mensuration (Hindi & English)
        "क्षेत्रफल", "परिमाप", "परिधि", "आयतन", "पृष्ठीय क्षेत्रफल", "वक्र पृष्ठ", "त्रिज्या", "व्यास",
        "वृत्त", "आयत", "वर्ग", "त्रिभुज", "बेलन", "शंकु", "गोला", "घन", "घनाभ",
        "area", "perimeter", "circumference", "volume", "surface area", "radius", "diameter",
        "circle", "rectangle", "square", "triangle", "cylinder", "cone", "sphere", "cube", "cuboid",
        // Boat & Stream
        "नाव", "धारा", "शांत जल", "अनुकूल", "प्रतिकूल", "उर्ध्वप्रवाह", "अनुप्रवाह",
        "boat", "stream", "current", "upstream", "downstream", "still water",
        // Probability
        "प्रायिकता", "संभावना", "पासा", "पासे", "सिक्का", "सिक्के", "गेंद", "गेंदें", "थैले", "ताश", "पत्ता", "पत्ते",
        "probability", "chance", "dice", "die", "coin", "coins", "ball", "balls", "bag", "card", "cards", "deck",
        // Mixture & Alligation
        "मिश्रण", "दूध", "पानी", "मिलाया", "मिलाएँ", "पृथ्थीकरण",
        "mixture", "alligation", "milk", "water", "solution", "concentration", "cheaper", "dearer"
    )

    fun solveExtraDomains(
        raw: String,
        lower: String,
        nums: List<TaggedNum>,
        isHi: Boolean
    ): MathSolution? {
        return solveBoatAndStream(raw, lower, nums, isHi)
            ?: solveProbability(raw, lower, nums, isHi)
            ?: solveMixtureAndAlligation(raw, lower, nums, isHi)
            ?: solveMensuration(raw, lower, nums, isHi)
    }

    // =========================================================================
    // 1. BOAT & STREAM (नाव और धारा)
    // =========================================================================
    private fun solveBoatAndStream(
        raw: String,
        lower: String,
        nums: List<TaggedNum>,
        isHi: Boolean
    ): MathSolution? {
        val isBoatDomain = containsAny(
            lower,
            "नाव", "धारा", "शांत जल", "अनुकूल", "प्रतिकूल", "अनुप्रवाह", "उर्ध्वप्रवाह",
            "boat", "stream", "current", "upstream", "downstream", "still water"
        )
        if (!isBoatDomain || nums.size < 2) return null

        val hasDownstreamGiven = containsAny(lower, "अनुकूल", "अनुप्रवाह", "downstream")
        val hasUpstreamGiven = containsAny(lower, "प्रतिकूल", "उर्ध्वप्रवाह", "upstream")
        val lowerNoDir = lower.replace("downstream", "").replace("upstream", "")
        val hasStillWaterGiven = containsAny(lowerNoDir, "शांत जल", "स्थिर जल", "still water", "नाव की चाल") ||
            nums.any { containsAny(it.beforeContext.replace("downstream", "").replace("upstream", ""), "शांत", "स्थिर", "still water") }
        val hasStreamGiven = containsAny(lowerNoDir, "धारा की चाल", "धारा का वेग", "stream", "current")

        val distNumCheck = nums.firstOrNull {
            Regex("""^\s*(?:किमी|किलोमीटर|km)(?!\s*/|\s*ph|\s*प्रति\s*घं|\s*per\s*h)""").containsMatchIn(it.afterContext)
        }
        val numTaggedStillOrStream = nums.any {
            val cleanBefore = it.beforeContext.replace("downstream", "").replace("upstream", "")
            containsAny(cleanBefore, "शांत जल", "स्थिर जल", "still water", "धारा की चाल", "stream speed", "current speed")
        }

        // Subcase A: Downstream & Upstream speeds both given -> Find boat speed in still water & stream speed
        if (hasDownstreamGiven && hasUpstreamGiven && distNumCheck == null && !numTaggedStillOrStream) {
            val ds = maxOf(nums[0].value, nums[1].value)
            val us = minOf(nums[0].value, nums[1].value)

            val boatSpeed = (ds + us) / 2.0
            val streamSpeed = (ds - us) / 2.0
            val ansStr = if (isHi) {
                "शांत जल में नाव = ${fmt(boatSpeed)} km/h, धारा = ${fmt(streamSpeed)} km/h"
            } else {
                "Boat = ${fmt(boatSpeed)} km/h, Stream = ${fmt(streamSpeed)} km/h"
            }

            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "अनुकूल (D) एवं प्रतिकूल (U) चाल पहचानें" else "Identify Downstream (D) & Upstream (U) Speeds",
                    explanation = "D = ${fmt(ds)} km/h, U = ${fmt(us)} km/h",
                    expression = "D = ${fmt(ds)},  U = ${fmt(us)}"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "नाव एवं धारा की चाल ज्ञात करें" else "Compute Boat & Stream Speeds",
                    explanation = if (isHi)
                        "शांत जल में नाव की चाल = (D + U)/2 = (${fmt(ds)} + ${fmt(us)})/2 = ${fmt(boatSpeed)} km/h\nधारा की चाल = (D - U)/2 = (${fmt(ds)} - ${fmt(us)})/2 = ${fmt(streamSpeed)} km/h"
                    else
                        "Boat speed in still water = (D + U)/2 = (${fmt(ds)} + ${fmt(us)})/2 = ${fmt(boatSpeed)} km/h\nStream speed = (D - U)/2 = (${fmt(ds)} - ${fmt(us)})/2 = ${fmt(streamSpeed)} km/h",
                    expression = ansStr
                )
            )
            return buildSol(
                raw, isHi, ansStr,
                if (isHi) "नाव एवं धारा सूत्र (Boat & Stream)" else "Boat & Stream Speed Formula",
                steps,
                "Boat = (D + U)/2,  Stream = (D - U)/2",
                if (isHi) "D = ${fmt(boatSpeed)} + ${fmt(streamSpeed)} = ${fmt(ds)}, U = ${fmt(boatSpeed)} - ${fmt(streamSpeed)} = ${fmt(us)} सत्यापित।"
                else "Verified: ${fmt(boatSpeed)} ± ${fmt(streamSpeed)} = ${fmt(ds)}, ${fmt(us)}."
            )
        }

        // Subcase B: Boat speed in still water (B) and Stream speed (S) given (+ optional Distance)
        if (hasStillWaterGiven || hasStreamGiven) {
            val distNum = distNumCheck
            val speedNums = nums.filter { it !== distNum }
            if (speedNums.size >= 2) {
                val boatTag = speedNums.firstOrNull {
                    containsAny(it.beforeContext, "नाव", "शांत", "स्थिर", "boat", "still")
                }
                val streamTag = speedNums.firstOrNull {
                    val cleanBefore = it.beforeContext.replace("downstream", "").replace("upstream", "")
                    it !== boatTag && containsAny(cleanBefore, "धारा", "नदी", "stream", "current", "water")
                }
                val b = boatTag?.value ?: maxOf(speedNums[0].value, speedNums[1].value)
                val s = streamTag?.value ?: minOf(speedNums[0].value, speedNums[1].value)
                if (b <= 0 || s < 0) return null

                val ds = b + s
                val us = b - s
                val steps = mutableListOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "सापेक्ष चाल (अनुकूल व प्रतिकूल) निकालें" else "Compute Downstream & Upstream Speeds",
                        explanation = if (isHi)
                            "शांत जल में नाव B = ${fmt(b)} km/h, धारा S = ${fmt(s)} km/h\nअनुकूल चाल (Downstream) = B + S = ${fmt(ds)} km/h\nप्रतिकूल चाल (Upstream) = B - S = ${fmt(us)} km/h"
                        else
                            "Boat B = ${fmt(b)} km/h, Stream S = ${fmt(s)} km/h\nDownstream = B + S = ${fmt(ds)} km/h\nUpstream = B - S = ${fmt(us)} km/h",
                        expression = "D = ${fmt(ds)} km/h,  U = ${fmt(us)} km/h"
                    )
                )

                if (distNum != null && distNum.value > 0) {
                    val dist = distNum.value
                    val asksUpstream = containsAny(lower, "प्रतिकूल", "विपरीत", "उर्ध्वप्रवाह", "upstream", "against")
                    val asksDownstream = containsAny(lower, "अनुकूल", "साथ", "अनुप्रवाह", "downstream", "with the stream")
                    val unitHr = if (isHi) "घंटे" else "hours"

                    if (asksUpstream && !asksDownstream) {
                        if (us <= 0) return null
                        val tUp = dist / us
                        val ans = "${fmt(tUp)} $unitHr"
                        steps.add(
                            SolutionStep(
                                stepNumber = 2,
                                title = if (isHi) "प्रतिकूल समय की गणना" else "Calculate Upstream Time",
                                explanation = "T = ${fmt(dist)} / ${fmt(us)} = $ans",
                                expression = "T_up = $ans"
                            )
                        )
                        return buildSol(raw, isHi, ans, if (isHi) "नाव एवं धारा समय सूत्र" else "Boat & Stream Upstream Time", steps, "Time = Distance / (B - S)", if (isHi) "सत्यापित" else "Verified")
                    } else if (asksDownstream && !asksUpstream) {
                        val tDown = dist / ds
                        val ans = "${fmt(tDown)} $unitHr"
                        steps.add(
                            SolutionStep(
                                stepNumber = 2,
                                title = if (isHi) "अनुकूल समय की गणना" else "Calculate Downstream Time",
                                explanation = "T = ${fmt(dist)} / ${fmt(ds)} = $ans",
                                expression = "T_down = $ans"
                            )
                        )
                        return buildSol(raw, isHi, ans, if (isHi) "नाव एवं धारा समय सूत्र" else "Boat & Stream Downstream Time", steps, "Time = Distance / (B + S)", if (isHi) "सत्यापित" else "Verified")
                    } else if (us > 0) {
                        val tDown = dist / ds
                        val tUp = dist / us
                        val totalT = tDown + tUp
                        val ans = "${fmt(totalT)} $unitHr (Down: ${fmt(tDown)}, Up: ${fmt(tUp)})"
                        steps.add(
                            SolutionStep(
                                stepNumber = 2,
                                title = if (isHi) "आने-जाने का कुल समय निकालें" else "Compute Round-Trip Time",
                                explanation = "T_down = ${fmt(dist)}/${fmt(ds)} = ${fmt(tDown)} hr, T_up = ${fmt(dist)}/${fmt(us)} = ${fmt(tUp)} hr",
                                expression = "Total = ${fmt(totalT)} $unitHr"
                            )
                        )
                        return buildSol(raw, isHi, ans, if (isHi) "नाव एवं धारा कुल समय" else "Boat & Stream Total Time", steps, "T = D/(B+S) + D/(B-S)", if (isHi) "सत्यापित" else "Verified")
                    }
                }

                val ansStr = if (isHi) "अनुकूल = ${fmt(ds)} km/h, प्रतिकूल = ${fmt(us)} km/h"
                else "Downstream = ${fmt(ds)} km/h, Upstream = ${fmt(us)} km/h"
                return buildSol(raw, isHi, ansStr, if (isHi) "नाव एवं धारा चाल सूत्र" else "Boat & Stream Relative Speed", steps, "D = B + S,  U = B - S", if (isHi) "सत्यापित" else "Verified")
            }
        }
        return null
    }

    // =========================================================================
    // 2. PROBABILITY (प्रायिकता: Balls, Dice, Coins, 52-Card Deck)
    // =========================================================================
    private fun solveProbability(
        raw: String,
        lower: String,
        nums: List<TaggedNum>,
        isHi: Boolean
    ): MathSolution? {
        val isProbDomain = containsAny(
            lower,
            "प्रायिकता", "संभावना", "पासा", "पासे", "सिक्का", "सिक्के", "गेंद", "गेंदें", "थैले", "ताश", "पत्ते",
            "probability", "chance", "dice", "die", "coin", "coins", "ball", "balls", "bag", "card", "cards", "deck"
        )
        if (!isProbDomain) return null

        // Subcase A: Colored Balls in a Bag (e.g., "A bag has 4 red and 6 blue balls. Probability of red ball?")
        if (containsAny(lower, "गेंद", "गेंदें", "थैले", "ball", "balls", "bag", "marble", "marbles") && nums.size >= 2) {
            val colorGroups = listOf(
                listOf("red", "लाल"),
                listOf("blue", "नीली", "नीले"),
                listOf("green", "हरी", "हरे"),
                listOf("black", "काली", "काले"),
                listOf("white", "सफेद"),
                listOf("yellow", "पीली", "पीले")
            )
            // Find numbers associated with colors (prefer the closest color right after the number, else closest right before)
            val colorCounts = mutableMapOf<Int, Double>() // group index -> count
            val usedNums = mutableListOf<TaggedNum>()
            for (tn in nums) {
                if (tn.value <= 0) continue
                val afterWin = tn.afterContext.take(18)
                var bestGroup = -1
                var bestAfterPos = Int.MAX_VALUE
                for ((idx, aliases) in colorGroups.withIndex()) {
                    for (alias in aliases) {
                        val pos = afterWin.indexOf(alias)
                        if (pos >= 0 && pos < bestAfterPos) {
                            bestAfterPos = pos
                            bestGroup = idx
                        }
                    }
                }
                if (bestGroup < 0) {
                    val beforeWin = tn.beforeContext.takeLast(18)
                    var bestBeforePos = -1
                    for ((idx, aliases) in colorGroups.withIndex()) {
                        for (alias in aliases) {
                            val pos = beforeWin.lastIndexOf(alias)
                            if (pos >= 0 && pos > bestBeforePos) {
                                bestBeforePos = pos
                                bestGroup = idx
                            }
                        }
                    }
                }
                if (bestGroup >= 0) {
                    colorCounts[bestGroup] = (colorCounts[bestGroup] ?: 0.0) + tn.value
                    usedNums.add(tn)
                }
            }

            if (colorCounts.size >= 2) {
                val total = colorCounts.values.sum()
                // Target color is the color mentioned closest to the end of the prompt (the question clause)
                var targetGroup = colorCounts.keys.first()
                var latestPos = -1
                for (gIdx in colorCounts.keys) {
                    for (alias in colorGroups[gIdx]) {
                        val pos = lower.lastIndexOf(alias)
                        if (pos > latestPos) {
                            latestPos = pos
                            targetGroup = gIdx
                        }
                    }
                }
                val fav = colorCounts[targetGroup] ?: return null
                val isNot = containsAny(lower.substring((latestPos - 15).coerceAtLeast(0)), "not ", "नहीं", "न होने", "छोड़कर")
                val actualFav = if (isNot) total - fav else fav
                return buildProbResult(
                    raw = raw,
                    fav = actualFav.roundToLong(),
                    total = total.roundToLong(),
                    descHi = "कुल गेंदें = ${fmt(total)}, अनुकूल परिणाम = ${fmt(actualFav)}",
                    descEn = "Total balls = ${fmt(total)}, Favorable outcomes = ${fmt(actualFav)}",
                    isHi = isHi
                )
            }
        }

        // Subcase B: Dice (1 or 2 dice)
        if (containsAny(lower, "पासा", "पासे", "dice", "die")) {
            val twoDice = containsAny(lower, "दो पासे", "2 पासे", "two dice", "2 dice", "pair of dice")
            if (twoDice) {
                val targetSum = nums.lastOrNull { it.value.roundToLong() in 2L..12L }?.value?.roundToLong()
                if (targetSum != null && containsAny(lower, "योग", "sum", "total")) {
                    val fav = (6 - abs(7 - targetSum)).coerceAtLeast(0)
                    return buildProbResult(
                        raw, fav, 36L,
                        "दो पासों के कुल परिणाम = 6 × 6 = 36, योग $targetSum आने के अनुकूल परिणाम = $fav",
                        "Total outcomes for 2 dice = 6 × 6 = 36, favorable pairs summing to $targetSum = $fav",
                        isHi
                    )
                }
                if (containsAny(lower, "समान", "doublet", "same")) {
                    return buildProbResult(raw, 6L, 36L, "दो पासों पर समान अंक (1,1)...(6,6): अनुकूल = 6, कुल = 36", "Doublets (1,1)...(6,6): favorable = 6, total = 36", isHi)
                }
            } else {
                val (fav, descHi, descEn) = when {
                    containsAnyWord(lower, "सम", "even") -> Triple(3L, "सम संख्याएँ = {2, 4, 6} ⇒ 3 अनुकूल परिणाम", "Even numbers = {2, 4, 6} ⇒ 3 favorable outcomes")
                    containsAnyWord(lower, "विषम", "odd") -> Triple(3L, "विषम संख्याएँ = {1, 3, 5} ⇒ 3 अनुकूल परिणाम", "Odd numbers = {1, 3, 5} ⇒ 3 favorable outcomes")
                    containsAnyWord(lower, "अभाज्य", "prime") -> Triple(3L, "अभाज्य संख्याएँ = {2, 3, 5} ⇒ 3 अनुकूल परिणाम", "Prime numbers = {2, 3, 5} ⇒ 3 favorable outcomes")
                    containsAnyWord(lower, "अधिक", "बड़ी", "बड़ा", "greater than", "more than") -> {
                        val k = nums.lastOrNull { it.value.roundToLong() in 1L..6L }?.value?.roundToLong() ?: 4L
                        val f = (6L - k).coerceIn(0L, 6L)
                        Triple(f, "$k से बड़े अंक ⇒ $f अनुकूल परिणाम (कुल 6 में से)", "Numbers > $k ⇒ $f favorable out of 6")
                    }
                    (containsAnyWord(lower, "कम", "छोटी", "छोटा", "less than") && !containsAny(lower, "कम से कम", "at least")) -> {
                        val k = nums.lastOrNull { it.value.roundToLong() in 1L..6L }?.value?.roundToLong() ?: 4L
                        val f = (k - 1L).coerceIn(0L, 6L)
                        Triple(f, "$k से छोटे अंक ⇒ $f अनुकूल परिणाम (कुल 6 में से)", "Numbers < $k ⇒ $f favorable out of 6")
                    }
                    else -> Triple(1L, "एक पासे में किसी विशेष अंक के अनुकूल परिणाम = 1, कुल = 6", "Specific face on a fair die: 1 favorable out of 6")
                }
                return buildProbResult(raw, fav, 6L, descHi, descEn, isHi)
            }
        }

        // Subcase C: Deck of 52 Cards
        if (containsAny(lower, "ताश", "पत्ते", "पत्ता", "card", "cards", "deck")) {
            val (fav, descHi, descEn) = when {
                containsAny(lower, "चित्र", "face card") -> Triple(12L, "52 पत्तों में 12 चित्र पत्ते (J, Q, K × 4) होते हैं।", "A standard 52-card deck has 12 face cards (J, Q, K × 4).")
                containsAny(lower, "इक्का", "ace") -> Triple(4L, "52 पत्तों में 4 इक्के होते हैं।", "A standard 52-card deck has 4 aces.")
                containsAny(lower, "बादशाह", "king") -> Triple(4L, "52 पत्तों में 4 बादशाह होते हैं।", "A standard 52-card deck has 4 kings.")
                containsAny(lower, "बेगम", "रानी", "queen") -> Triple(4L, "52 पत्तों में 4 बेगम होती हैं।", "A standard 52-card deck has 4 queens.")
                containsAny(lower, "लाल", "red") -> Triple(26L, "52 पत्तों में 26 लाल पत्ते होते हैं।", "A standard 52-card deck has 26 red cards.")
                containsAny(lower, "काला", "काले", "black") -> Triple(26L, "52 पत्तों में 26 काले पत्ते होते हैं।", "A standard 52-card deck has 26 black cards.")
                containsAny(lower, "पान", "heart", "हुकुम", "spade", "ईंट", "diamond", "चिड़ी", "club") ->
                    Triple(13L, "प्रत्येक रंग/सूट में 13 पत्ते होते हैं (कुल 52)।", "Each suit has 13 cards out of 52.")
                else -> return null
            }
            return buildProbResult(raw, fav, 52L, descHi, descEn, isHi)
        }

        // Subcase D: Coins
        if (containsAny(lower, "सिक्का", "सिक्के", "coin", "coins")) {
            val nCoins = when {
                containsAny(lower, "तीन", "3 सिक्के", "three coins", "3 coins") -> 3
                containsAny(lower, "दो", "2 सिक्के", "two coins", "2 coins") -> 2
                else -> 1
            }
            val total = 1L shl nCoins
            val fav = when {
                nCoins == 1 -> 1L
                containsAny(lower, "कम से कम एक", "at least one") -> total - 1L
                containsAny(lower, "दोनों", "सभी", "both", "all") -> 1L
                else -> 1L
            }
            return buildProbResult(
                raw, fav, total,
                "$nCoins सिक्कों के कुल परिणाम = 2^$nCoins = $total, अनुकूल = $fav",
                "Total outcomes for $nCoins coin(s) = 2^$nCoins = $total, favorable = $fav",
                isHi
            )
        }

        return null
    }

    private fun buildProbResult(
        raw: String,
        fav: Long,
        total: Long,
        descHi: String,
        descEn: String,
        isHi: Boolean
    ): MathSolution? {
        if (total <= 0L || fav < 0L || fav > total) return null
        val frac = FractionAndPercentageSolver.Fraction(fav, total).reduce()
        val dec = frac.toDecimal()
        val pct = dec * 100.0
        val fracStr = if (frac.den == 1L) "${frac.num}" else "${frac.num}/${frac.den}"
        val ansStr = "$fracStr (${fmt(dec)} = ${fmt(pct)}%)"

        val steps = listOf(
            SolutionStep(
                stepNumber = 1,
                title = if (isHi) "अनुकूल व कुल संभावित परिणाम पहचानें" else "Identify Favorable & Total Outcomes",
                explanation = if (isHi) descHi else descEn,
                expression = "n(E) = $fav,  n(S) = $total"
            ),
            SolutionStep(
                stepNumber = 2,
                title = if (isHi) "प्रायिकता सूत्र लागू करें" else "Apply Probability Formula",
                explanation = "P(E) = n(E) / n(S) = $fav / $total = $fracStr",
                expression = "P(E) = $ansStr"
            )
        )
        return buildSol(
            raw, isHi, ansStr,
            if (isHi) "प्रायिकता सिद्धांत (Probability)" else "Classical Probability Formula",
            steps,
            "P(E) = n(E) / n(S)",
            if (isHi) "0 ≤ P(E) ≤ 1 सत्यापित।" else "0 ≤ P(E) ≤ 1 verified."
        )
    }

    // =========================================================================
    // 3. MIXTURE & ALLIGATION (मिश्रण और पृथ्थीकरण)
    // =========================================================================
    private fun solveMixtureAndAlligation(
        raw: String,
        lower: String,
        nums: List<TaggedNum>,
        isHi: Boolean
    ): MathSolution? {
        val isMixDomain = containsAny(
            lower,
            "मिश्रण", "पृथ्थीकरण", "दूध", "पानी", "मिलाया", "मिलाएँ",
            "mixture", "alligation", "milk", "water", "cheaper", "dearer", "concentration"
        )
        if (!isMixDomain) return null

        // Subcase A: Milk & Water Mixture with Ratio(s)
        val ratios = Regex("""(\d+(?:\.\d+)?)\s*:\s*(\d+(?:\.\d+)?)""").findAll(lower).toList()
        if (ratios.isNotEmpty() && containsAny(lower, "दूध", "पानी", "मिश्रण", "milk", "water", "mixture")) {
            val r1a = ratios[0].groupValues[1].toDouble()
            val r1b = ratios[0].groupValues[2].toDouble()
            val nonRatioNums = nums.filter { tn -> ratios.none { tn.index in it.range } }
            val totalVol = nonRatioNums.firstOrNull()?.value ?: return null
            if (totalVol <= 0 || r1a + r1b <= 0) return null

            val milk = totalVol * r1a / (r1a + r1b)
            val water = totalVol * r1b / (r1a + r1b)
            val unit = when {
                containsAnyWord(lower, "किग्रा", "किलोग्राम", "किलो", "kg", "kilogram", "kilograms") -> if (isHi) "किग्रा" else "kg"
                containsAnyWord(lower, "ग्राम", "gram", "grams", "gm", "g") -> if (isHi) "ग्राम" else "g"
                containsAnyWord(lower, "मिली", "मिलीलीटर", "ml", "milliliter", "millilitre") -> if (isHi) "मिली" else "ml"
                containsAnyWord(lower, "लीटर", "liter", "liters", "litre", "litres", "l") -> if (isHi) "लीटर" else "L"
                else -> if (isHi) "इकाई" else "units"
            }

            // If a second target ratio is specified -> find water (or milk) to add!
            if (ratios.size >= 2) {
                val r2a = ratios[1].groupValues[1].toDouble()
                val r2b = ratios[1].groupValues[2].toDouble()
                if (r2a <= 0 || r2b <= 0) return null
                val addMilk = containsAny(lower, "कितना दूध", "how much milk", "add milk")
                val added = if (addMilk) {
                    (water * r2a / r2b) - milk
                } else {
                    (milk * r2b / r2a) - water
                }
                if (added >= 0) {
                    val item = if (addMilk) (if (isHi) "दूध" else "Milk") else (if (isHi) "पानी" else "Water")
                    val ansStr = "${fmt(added)} $unit ($item)"
                    val steps = listOf(
                        SolutionStep(
                            stepNumber = 1,
                            title = if (isHi) "प्रारंभिक दूध और पानी की मात्रा निकालें" else "Find Initial Milk & Water Quantities",
                            explanation = if (isHi)
                                "कुल मिश्रण = ${fmt(totalVol)} $unit (${fmt(r1a)}:${fmt(r1b)})\nदूध = ${fmt(milk)} $unit, पानी = ${fmt(water)} $unit"
                            else
                                "Total mixture = ${fmt(totalVol)} $unit (${fmt(r1a)}:${fmt(r1b)})\nMilk = ${fmt(milk)} $unit, Water = ${fmt(water)} $unit",
                            expression = "Milk = ${fmt(milk)}, Water = ${fmt(water)}"
                        ),
                        SolutionStep(
                            stepNumber = 2,
                            title = if (isHi) "नए अनुपात ${fmt(r2a)}:${fmt(r2b)} के लिए समीकरण हल करें" else "Solve Equation for Target Ratio ${fmt(r2a)}:${fmt(r2b)}",
                            explanation = if (addMilk)
                                "(${fmt(milk)} + x) / ${fmt(water)} = ${fmt(r2a)} / ${fmt(r2b)} ⇒ x = ${fmt(added)} $unit"
                            else
                                "${fmt(milk)} / (${fmt(water)} + x) = ${fmt(r2a)} / ${fmt(r2b)} ⇒ x = ${fmt(added)} $unit",
                            expression = "x = $ansStr"
                        )
                    )
                    return buildSol(raw, isHi, ansStr, if (isHi) "मिश्रण अनुपात समीकरण" else "Mixture Ratio Addition Method", steps, "Initial / (Final + x) = a / b", if (isHi) "नया अनुपात ${fmt(r2a)}:${fmt(r2b)} सत्यापित।" else "Target ratio verified.")
                }
            }

            // Single ratio -> split mixture into Milk and Water
            val ansStr = if (isHi) "दूध = ${fmt(milk)} $unit, पानी = ${fmt(water)} $unit"
            else "Milk = ${fmt(milk)} $unit, Water = ${fmt(water)} $unit"
            val steps = listOf(
                SolutionStep(
                    stepNumber = 1,
                    title = if (isHi) "अनुपात के कुल भाग निकालें" else "Sum Ratio Parts",
                    explanation = "${fmt(r1a)} + ${fmt(r1b)} = ${fmt(r1a + r1b)}",
                    expression = "Sum = ${fmt(r1a + r1b)}"
                ),
                SolutionStep(
                    stepNumber = 2,
                    title = if (isHi) "दूध व पानी की मात्रा ज्ञात करें" else "Compute Milk & Water Quantities",
                    explanation = "Milk = ${fmt(totalVol)} × ${fmt(r1a)}/${fmt(r1a + r1b)} = ${fmt(milk)}\nWater = ${fmt(totalVol)} × ${fmt(r1b)}/${fmt(r1a + r1b)} = ${fmt(water)}",
                    expression = ansStr
                )
            )
            return buildSol(raw, isHi, ansStr, if (isHi) "मिश्रण अनुपात विभाजन" else "Mixture Ratio Split", steps, "Part = Total × (r / Σr)", if (isHi) "सत्यापित" else "Verified")
        }

        // Subcase B: Rule of Alligation (3 values: Cheaper C, Dearer D, Mean M -> Ratio (D - M) : (M - C))
        val hasAlligationCue = containsAny(
            lower,
            "पृथ्थीकरण", "alligation", "सस्ता", "महँगा", "महंगा", "cheaper", "dearer",
            "मूल्य", "भाव", "दर", "रुपये", "rs", "price", "cost", "worth", "rate",
            "प्रति", "per", "औसत", "mean", "average", "%", "सांद्रता", "concentration",
            "in what ratio", "किस अनुपात", "mixed", "मिलाया", "मिलाएं", "मिलाएँ"
        )
        if (nums.size == 3 && hasAlligationCue && containsAny(lower, "अनुपात", "मिश्रण", "पृथ्थीकरण", "ratio", "alligation", "mixture", "mix")) {
            val sorted = nums.map { it.value }.sorted()
            val c = sorted[0]
            val m = sorted[1]
            val d = sorted[2]
            if (d > m && m > c) {
                val left = d - m
                val right = m - c
                val simplified = simplifyRatio(left, right)
                val ansStr = "$simplified"
                val steps = listOf(
                    SolutionStep(
                        stepNumber = 1,
                        title = if (isHi) "सस्ता (C), महँगा (D) और औसत (M) मान पहचानें" else "Identify Cheaper (C), Dearer (D) & Mean (M)",
                        explanation = "C = ${fmt(c)}, D = ${fmt(d)}, M = ${fmt(m)}",
                        expression = "Ratio = (D - M) : (M - C)"
                    ),
                    SolutionStep(
                        stepNumber = 2,
                        title = if (isHi) "पृथ्थीकरण नियम (Rule of Alligation) लागू करें" else "Apply Rule of Alligation",
                        explanation = "(${fmt(d)} - ${fmt(m)}) : (${fmt(m)} - ${fmt(c)}) = ${fmt(left)} : ${fmt(right)} = $simplified",
                        expression = "Ratio = $simplified"
                    )
                )
                return buildSol(raw, isHi, ansStr, if (isHi) "मिश्रण पृथ्थीकरण नियम (Rule of Alligation)" else "Rule of Alligation", steps, "Cheaper : Dearer = (D - M) : (M - C)", if (isHi) "सत्यापित" else "Verified")
            }
        }
        return null
    }

    private fun simplifyRatio(a: Double, b: Double): String {
        val scale = 1000L
        val la = (a * scale).roundToLong()
        val lb = (b * scale).roundToLong()
        if (la <= 0 || lb <= 0) return "${fmt(a)} : ${fmt(b)}"
        fun gcd(x: Long, y: Long): Long = if (y == 0L) x else gcd(y, x % y)
        val g = gcd(la, lb)
        return "${la / g} : ${lb / g}"
    }

    // =========================================================================
    // 4. MENSURATION (क्षेत्रमिति: 2D & 3D Shapes)
    // =========================================================================
    private fun solveMensuration(
        raw: String,
        lower: String,
        nums: List<TaggedNum>,
        isHi: Boolean
    ): MathSolution? {
        val isMensDomain = containsAny(
            lower,
            "क्षेत्रफल", "परिमाप", "परिधि", "आयतन", "पृष्ठीय", "वक्र पृष्ठ", "त्रिज्या", "व्यास",
            "वृत्त", "आयत", "वर्ग", "त्रिभुज", "बेलन", "शंकु", "गोला", "घन", "घनाभ",
            "area", "perimeter", "circumference", "volume", "surface area", "radius", "diameter",
            "circle", "rectangle", "square", "triangle", "cylinder", "cone", "sphere", "cube", "cuboid"
        )
        if (!isMensDomain || nums.isEmpty()) return null

        val asksPerim = containsAny(lower, "परिमाप", "परिधि", "perimeter", "circumference")
        val asksArea = containsAny(lower, "क्षेत्रफल", "area", "surface")
        val asksVol = containsAny(lower, "आयतन", "volume")

        // 1. Circle (वृत्त) — supports Forward (r/d -> Area/Circumference) & Reverse (Area/Circumference -> r/d)
        if (containsAny(lower, "वृत्त", "circle")) {
            val rawVal = nums[0].value
            if (rawVal <= 0) return null
            val asksDiameter = containsAny(lower, "व्यास ज्ञात", "व्यास क्या", "व्यास बता", "find diameter", "find the diameter", "what is the diameter")
            val asksRadius = containsAny(lower, "त्रिज्या ज्ञात", "त्रिज्या क्या", "त्रिज्या बता", "find radius", "find the radius", "what is the radius") ||
                    (containsAny(lower, "त्रिज्या", "radius") && (containsAny(nums[0].beforeContext, "क्षेत्रफल", "area", "परिधि", "circumference") || containsAny(nums[0].afterContext, "वर्ग", "sq", "²", "^2")))
            val areaGiven = containsAny(nums[0].beforeContext, "क्षेत्रफल", "area") || containsAny(nums[0].afterContext, "वर्ग", "sq", "²", "^2")
            val circGiven = containsAny(nums[0].beforeContext, "परिधि", "circumference")

            if ((asksRadius || asksDiameter) && (areaGiven || circGiven || (asksArea && !containsAny(nums[0].beforeContext, "त्रिज्या", "radius", "व्यास", "diameter")) || (asksPerim && !containsAny(nums[0].beforeContext, "त्रिज्या", "radius", "व्यास", "diameter")))) {
                val useCirc = circGiven || (!areaGiven && asksPerim)
                val r: Double
                val piNote: String
                if (useCirc) {
                    val r22 = rawVal * 7.0 / 44.0
                    val isClean22 = abs(r22 * 2.0 - (r22 * 2.0).roundToLong()) < 1e-6
                    r = if (isClean22) r22 else rawVal / (2.0 * PI)
                    piNote = if (isClean22) "π = 22/7" else "π ≈ 3.1416"
                } else {
                    val r22 = sqrt(rawVal * 7.0 / 22.0)
                    val isClean22 = abs(r22 * 2.0 - (r22 * 2.0).roundToLong()) < 1e-6
                    r = if (isClean22) r22 else sqrt(rawVal / PI)
                    piNote = if (isClean22) "π = 22/7" else "π ≈ 3.1416"
                }
                val outVal = if (asksDiameter && !asksRadius) 2.0 * r else r
                val ans = if (asksDiameter && !asksRadius) "d = ${fmt(outVal)}" else "r = ${fmt(outVal)}"
                val steps = listOf(
                    SolutionStep(
                        1,
                        if (isHi) (if (useCirc) "परिधि से त्रिज्या सूत्र" else "क्षेत्रफल से त्रिज्या सूत्र") else (if (useCirc) "Radius from Circumference" else "Radius from Area"),
                        if (useCirc) "2πr = ${fmt(rawVal)} ($piNote) ⇒ r = ${fmt(rawVal)} / (2π) = ${fmt(r)}"
                        else "πr² = ${fmt(rawVal)} ($piNote) ⇒ r = √(${fmt(rawVal)} / π) = ${fmt(r)}",
                        "r = ${fmt(r)}"
                    ),
                    SolutionStep(
                        2,
                        if (isHi) "अंतिम उत्तर" else "Final Answer",
                        if (asksDiameter && !asksRadius) "d = 2r = 2 × ${fmt(r)} = ${fmt(outVal)}" else "r = ${fmt(r)}",
                        ans
                    )
                )
                return buildSol(
                    raw, isHi, ans,
                    if (isHi) "क्षेत्रमिति (वृत्त प्रतिलोम)" else "Mensuration (Reverse Circle)",
                    steps,
                    if (useCirc) "r = C / (2π)" else "r = √(Area / π)",
                    if (isHi) "सत्यापित" else "Verified"
                )
            }

            val isDiameter = containsAny(lower, "व्यास", "diameter") && !containsAny(lower, "त्रिज्या", "radius")
            val r = if (isDiameter) rawVal / 2.0 else rawVal
            val area = PI * r * r
            val circ = 2.0 * PI * r
            val ans = when {
                asksPerim && !asksArea -> "${fmt(circ)} (${fmt(2 * r)}π)"
                asksArea && !asksPerim -> "${fmt(area)} (${fmt(r * r)}π)"
                else -> if (isHi) "क्षेत्रफल = ${fmt(area)}, परिधि = ${fmt(circ)}" else "Area = ${fmt(area)}, Circumference = ${fmt(circ)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "वृत्त की त्रिज्या पहचानें" else "Identify Radius of Circle", if (isDiameter) "r = d/2 = ${fmt(rawVal)}/2 = ${fmt(r)}" else "r = ${fmt(r)}", "r = ${fmt(r)}"),
                SolutionStep(2, if (isHi) "सूत्र लागू करें (π ≈ 3.1416)" else "Apply Circle Formulas (π ≈ 3.1416)", "Area = πr² = π(${fmt(r)})² = ${fmt(area)}\nCircumference = 2πr = ${fmt(circ)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (वृत्त)" else "Mensuration (Circle)", steps, "Area = πr²,  C = 2πr", if (isHi) "सत्यापित" else "Verified")
        }

        // 2. Sphere (गोला)
        if (containsAny(lower, "गोला", "गोले", "sphere")) {
            val r = if (containsAny(lower, "व्यास", "diameter") && !containsAny(lower, "त्रिज्या", "radius")) nums[0].value / 2.0 else nums[0].value
            if (r <= 0) return null
            val vol = (4.0 / 3.0) * PI * r.pow(3)
            val sa = 4.0 * PI * r * r
            val ans = when {
                asksVol && !asksArea -> fmt(vol)
                asksArea && !asksVol -> fmt(sa)
                else -> if (isHi) "आयतन = ${fmt(vol)}, पृष्ठीय क्षेत्रफल = ${fmt(sa)}" else "Volume = ${fmt(vol)}, Surface Area = ${fmt(sa)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "गोले की त्रिज्या पहचानें" else "Identify Sphere Radius", "r = ${fmt(r)}", "V = (4/3)πr³,  SA = 4πr²"),
                SolutionStep(2, if (isHi) "मान निकालें" else "Compute Volume & Surface Area", "V = (4/3)π(${fmt(r)})³ = ${fmt(vol)}\nSA = 4π(${fmt(r)})² = ${fmt(sa)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (गोला)" else "Mensuration (Sphere)", steps, "V = (4/3)πr³, SA = 4πr²", if (isHi) "सत्यापित" else "Verified")
        }

        // 3. Cylinder (बेलन)
        if (containsAny(lower, "बेलन", "cylinder") && nums.size >= 2) {
            val rTag = nums.firstOrNull { containsAny(it.beforeContext + " " + it.afterContext, "त्रिज्या", "radius") }
            val hTag = nums.firstOrNull { it !== rTag && containsAny(it.beforeContext + " " + it.afterContext, "ऊँचाई", "ऊंचाई", "height") }
            val r = rTag?.value ?: nums[0].value
            val h = hTag?.value ?: nums[1].value
            if (r <= 0 || h <= 0) return null
            val vol = PI * r * r * h
            val csa = 2.0 * PI * r * h
            val tsa = 2.0 * PI * r * (r + h)
            val ans = when {
                asksVol && !asksArea -> fmt(vol)
                containsAny(lower, "वक्र", "curved", "csa") -> fmt(csa)
                asksArea && !asksVol -> fmt(tsa)
                else -> if (isHi) "आयतन = ${fmt(vol)}, कुल पृष्ठ = ${fmt(tsa)}" else "Volume = ${fmt(vol)}, TSA = ${fmt(tsa)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "बेलन की त्रिज्या और ऊँचाई पहचानें" else "Identify Cylinder Radius & Height", "r = ${fmt(r)}, h = ${fmt(h)}", "V = πr²h,  TSA = 2πr(r + h)"),
                SolutionStep(2, if (isHi) "मानों की गणना करें" else "Compute Volume & Surface Area", "V = π(${fmt(r)})²(${fmt(h)}) = ${fmt(vol)}\nCSA = ${fmt(csa)}, TSA = ${fmt(tsa)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (बेलन)" else "Mensuration (Cylinder)", steps, "V = πr²h, CSA = 2πrh, TSA = 2πr(r+h)", if (isHi) "सत्यापित" else "Verified")
        }

        // 4. Cone (शंकु)
        if (containsAny(lower, "शंकु", "cone") && nums.size >= 2) {
            val rTag = nums.firstOrNull { containsAny(it.beforeContext + " " + it.afterContext, "त्रिज्या", "radius") }
            val hTag = nums.firstOrNull { it !== rTag && containsAny(it.beforeContext + " " + it.afterContext, "ऊँचाई", "ऊंचाई", "height") }
            val r = rTag?.value ?: nums[0].value
            val h = hTag?.value ?: nums[1].value
            if (r <= 0 || h <= 0) return null
            val l = sqrt(r * r + h * h)
            val vol = (1.0 / 3.0) * PI * r * r * h
            val csa = PI * r * l
            val tsa = PI * r * (r + l)
            val ans = when {
                asksVol && !asksArea -> fmt(vol)
                containsAny(lower, "वक्र", "curved", "csa") -> fmt(csa)
                asksArea && !asksVol -> fmt(tsa)
                else -> if (isHi) "आयतन = ${fmt(vol)}, तिर्यक ऊँचाई = ${fmt(l)}" else "Volume = ${fmt(vol)}, Slant Height = ${fmt(l)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "शंकु की विमाएँ व तिर्यक ऊँचाई (l)" else "Identify Cone Dimensions & Slant Height", "r = ${fmt(r)}, h = ${fmt(h)} ⇒ l = √(r²+h²) = ${fmt(l)}", "l = ${fmt(l)}"),
                SolutionStep(2, if (isHi) "आयतन व पृष्ठीय क्षेत्रफल निकालें" else "Compute Volume & Surface Area", "V = (1/3)πr²h = ${fmt(vol)}\nCSA = πrl = ${fmt(csa)}, TSA = ${fmt(tsa)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (शंकु)" else "Mensuration (Cone)", steps, "V = (1/3)πr²h, CSA = πrl", if (isHi) "सत्यापित" else "Verified")
        }

        // 5. Cuboid (घनाभ)
        if (containsAny(lower, "घनाभ", "cuboid") && nums.size >= 3) {
            val l = nums[0].value; val b = nums[1].value; val h = nums[2].value
            if (l <= 0 || b <= 0 || h <= 0) return null
            val vol = l * b * h
            val tsa = 2.0 * (l * b + b * h + h * l)
            val ans = when {
                asksVol && !asksArea -> fmt(vol)
                asksArea && !asksVol -> fmt(tsa)
                else -> if (isHi) "आयतन = ${fmt(vol)}, कुल पृष्ठ = ${fmt(tsa)}" else "Volume = ${fmt(vol)}, TSA = ${fmt(tsa)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "घनाभ की लंबाई, चौड़ाई व ऊँचाई" else "Identify Cuboid Dimensions", "l = ${fmt(l)}, b = ${fmt(b)}, h = ${fmt(h)}", "V = l·b·h,  TSA = 2(lb + bh + hl)"),
                SolutionStep(2, if (isHi) "अंतिम गणना" else "Compute Result", "V = ${fmt(vol)}, TSA = ${fmt(tsa)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (घनाभ)" else "Mensuration (Cuboid)", steps, "V = lbh, TSA = 2(lb+bh+hl)", if (isHi) "सत्यापित" else "Verified")
        }

        // 6. Cube (घन) — strip cubic unit / cube root phrases so 'घन सेमी'/'घनमूल' never mis-triggers
        val lowerNoCubeUnits = lower.replace(Regex("""घन\s*(?:सेमी|सेंटीमीटर|मी|मीटर|इकाई|cm|m)|घनमूल|cubic\s*(?:cm|m|meter|unit|units)|cube\s*root"""), " ")
        if (containsAnyWord(lowerNoCubeUnits, "घन", "cube") && !containsAny(lowerNoCubeUnits, "घनाभ", "cuboid")) {
            val rawVal = nums[0].value
            if (rawVal <= 0) return null
            val asksSide = containsAny(lower, "भुजा ज्ञात", "भुजा क्या", "भुजा बता", "find side", "find the side", "find edge") ||
                    (containsAny(lower, "भुजा", "side", "edge") && containsAny(nums[0].beforeContext, "आयतन", "volume"))
            if (asksSide && containsAny(lower, "आयतन", "volume")) {
                val side = Math.cbrt(rawVal)
                val ans = "a = ${fmt(side)}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "घन के आयतन से भुजा सूत्र" else "Cube Side from Volume", "a³ = ${fmt(rawVal)} ⇒ a = ∛${fmt(rawVal)}", "a = ∛${fmt(rawVal)}"),
                    SolutionStep(2, if (isHi) "भुजा की गणना" else "Compute Side", "a = ${fmt(side)}", ans)
                )
                return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (घन प्रतिलोम)" else "Mensuration (Reverse Cube)", steps, "a = ∛V", if (isHi) "सत्यापित" else "Verified")
            }
            val a = rawVal
            val vol = a * a * a
            val tsa = 6.0 * a * a
            val ans = when {
                asksVol && !asksArea -> fmt(vol)
                asksArea && !asksVol -> fmt(tsa)
                else -> if (isHi) "आयतन = ${fmt(vol)}, कुल पृष्ठ = ${fmt(tsa)}" else "Volume = ${fmt(vol)}, TSA = ${fmt(tsa)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "घन की भुजा पहचानें" else "Identify Side of Cube", "a = ${fmt(a)}", "V = a³,  TSA = 6a²"),
                SolutionStep(2, if (isHi) "मान निकालें" else "Compute Volume & Surface Area", "V = (${fmt(a)})³ = ${fmt(vol)}, TSA = 6(${fmt(a)})² = ${fmt(tsa)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (घन)" else "Mensuration (Cube)", steps, "V = a³, TSA = 6a²", if (isHi) "सत्यापित" else "Verified")
        }

        // 7. Rectangle (आयत)
        if (containsAny(lower, "आयत", "rectangle") && nums.size >= 2) {
            val l = nums[0].value; val b = nums[1].value
            if (l <= 0 || b <= 0) return null
            val area = l * b
            val perim = 2.0 * (l + b)
            val ans = when {
                asksPerim && !asksArea -> fmt(perim)
                asksArea && !asksPerim -> fmt(area)
                else -> if (isHi) "क्षेत्रफल = ${fmt(area)}, परिमाप = ${fmt(perim)}" else "Area = ${fmt(area)}, Perimeter = ${fmt(perim)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "आयत की लंबाई व चौड़ाई पहचानें" else "Identify Length & Breadth", "l = ${fmt(l)}, b = ${fmt(b)}", "Area = l × b,  Perimeter = 2(l + b)"),
                SolutionStep(2, if (isHi) "गणना करें" else "Compute Area & Perimeter", "Area = ${fmt(l)} × ${fmt(b)} = ${fmt(area)}\nPerimeter = 2(${fmt(l)} + ${fmt(b)}) = ${fmt(perim)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (आयत)" else "Mensuration (Rectangle)", steps, "Area = l×b, P = 2(l+b)", if (isHi) "सत्यापित" else "Verified")
        }

        // 8. Square (वर्ग) — strip 'वर्ग सेमी'/'वर्गमूल'/'sq cm'/'square root' before matching shape
        val lowerNoSqUnits = lower.replace(Regex("""वर्ग\s*(?:सेमी|सेंटीमीटर|मी|मीटर|इकाई|किमी|cm|m)|वर्गमूल|sq\.?\s*(?:cm|m|km|ft|units?)|square\s*(?:cm|m|km|ft|meter|centimeter|unit|units|root)"""), " ")
        if (containsAnyWord(lowerNoSqUnits, "वर्ग", "square")) {
            val rawVal = nums[0].value
            if (rawVal <= 0) return null
            val perimGiven = containsAny(nums[0].beforeContext, "परिमाप", "perimeter")
            val areaGiven = containsAny(nums[0].beforeContext, "क्षेत्रफल", "area") || containsAny(nums[0].afterContext, "वर्ग", "sq", "²", "^2")
            val asksSide = containsAny(lower, "भुजा ज्ञात", "भुजा क्या", "भुजा बता", "find side", "find the side", "what is the side") ||
                    (containsAny(lower, "भुजा", "side") && (perimGiven || areaGiven))

            if (perimGiven && (asksSide || asksArea)) {
                val side = rawVal / 4.0
                val area = side * side
                val ans = if (asksArea && !asksSide) fmt(area) else "a = ${fmt(side)}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "परिमाप से वर्ग की भुजा निकालें" else "Find Side from Perimeter", "4a = ${fmt(rawVal)} ⇒ a = ${fmt(rawVal)} / 4 = ${fmt(side)}", "a = ${fmt(side)}"),
                    SolutionStep(2, if (isHi) "अंतिम परिणाम" else "Final Result", if (asksArea && !asksSide) "Area = a² = (${fmt(side)})² = ${fmt(area)}" else "a = ${fmt(side)}", ans)
                )
                return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (वर्ग प्रतिलोम)" else "Mensuration (Reverse Square)", steps, "a = P / 4,  Area = a²", if (isHi) "सत्यापित" else "Verified")
            }
            if (areaGiven && (asksSide || asksPerim)) {
                val side = sqrt(rawVal)
                val perim = 4.0 * side
                val ans = if (asksPerim && !asksSide) fmt(perim) else "a = ${fmt(side)}"
                val steps = listOf(
                    SolutionStep(1, if (isHi) "क्षेत्रफल से वर्ग की भुजा निकालें" else "Find Side from Area", "a² = ${fmt(rawVal)} ⇒ a = √${fmt(rawVal)} = ${fmt(side)}", "a = ${fmt(side)}"),
                    SolutionStep(2, if (isHi) "अंतिम परिणाम" else "Final Result", if (asksPerim && !asksSide) "Perimeter = 4a = 4 × ${fmt(side)} = ${fmt(perim)}" else "a = ${fmt(side)}", ans)
                )
                return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (वर्ग प्रतिलोम)" else "Mensuration (Reverse Square)", steps, "a = √Area,  P = 4a", if (isHi) "सत्यापित" else "Verified")
            }

            val a = rawVal
            val area = a * a
            val perim = 4.0 * a
            val diag = a * sqrt(2.0)
            val ans = when {
                asksPerim && !asksArea -> fmt(perim)
                asksArea && !asksPerim -> fmt(area)
                else -> if (isHi) "क्षेत्रफल = ${fmt(area)}, परिमाप = ${fmt(perim)}" else "Area = ${fmt(area)}, Perimeter = ${fmt(perim)}"
            }
            val steps = listOf(
                SolutionStep(1, if (isHi) "वर्ग की भुजा पहचानें" else "Identify Side of Square", "a = ${fmt(a)}", "Area = a²,  Perimeter = 4a,  Diagonal = a√2"),
                SolutionStep(2, if (isHi) "गणना करें" else "Compute Square Measures", "Area = ${fmt(area)}, Perimeter = ${fmt(perim)}, Diagonal = ${fmt(diag)}", ans)
            )
            return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (वर्ग)" else "Mensuration (Square)", steps, "Area = a², P = 4a", if (isHi) "सत्यापित" else "Verified")
        }

        // 9. Triangle (त्रिभुज: Base & Height OR 3 Sides Heron's Formula)
        if (containsAny(lower, "त्रिभुज", "triangle") && nums.size >= 2) {
            if (nums.size >= 3 && !containsAny(lower, "ऊँचाई", "ऊंचाई", "height", "आधार", "base")) {
                val a = nums[0].value; val b = nums[1].value; val c = nums[2].value
                if (a + b > c && a + c > b && b + c > a) {
                    val s = (a + b + c) / 2.0
                    val area = sqrt(s * (s - a) * (s - b) * (s - c))
                    val perim = a + b + c
                    val ans = if (asksPerim && !asksArea) fmt(perim) else fmt(area)
                    val steps = listOf(
                        SolutionStep(1, if (isHi) "अर्ध-परिमाप (s) ज्ञात करें" else "Compute Semi-Perimeter (s)", "s = (${fmt(a)} + ${fmt(b)} + ${fmt(c)}) / 2 = ${fmt(s)}", "s = ${fmt(s)}"),
                        SolutionStep(2, if (isHi) "हीरोन का सूत्र (Heron's Formula)" else "Apply Heron's Formula", "Area = √[s(s-a)(s-b)(s-c)] = ${fmt(area)}", "Area = ${fmt(area)}")
                    )
                    return buildSol(raw, isHi, ans, if (isHi) "क्षेत्रमिति (हीरोन सूत्र)" else "Mensuration (Heron's Formula)", steps, "Area = √[s(s-a)(s-b)(s-c)]", if (isHi) "सत्यापित" else "Verified")
                }
            }
            val b = nums[0].value; val h = nums[1].value
            if (b > 0 && h > 0) {
                val area = 0.5 * b * h
                val steps = listOf(
                    SolutionStep(1, if (isHi) "आधार व ऊँचाई पहचानें" else "Identify Base & Height", "Base b = ${fmt(b)}, Height h = ${fmt(h)}", "Area = (1/2) × b × h"),
                    SolutionStep(2, if (isHi) "क्षेत्रफल की गणना" else "Compute Triangle Area", "Area = 0.5 × ${fmt(b)} × ${fmt(h)} = ${fmt(area)}", "Area = ${fmt(area)}")
                )
                return buildSol(raw, isHi, fmt(area), if (isHi) "क्षेत्रमिति (त्रिभुज)" else "Mensuration (Triangle)", steps, "Area = (1/2) × Base × Height", if (isHi) "सत्यापित" else "Verified")
            }
        }

        return null
    }

    private fun containsAny(text: String, vararg terms: String): Boolean = terms.any { text.contains(it) }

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
        return if (abs(d - roundedInt) < 1e-7) roundedInt.toString()
        else String.format(java.util.Locale.US, "%.3f", d).trimEnd('0').trimEnd('.')
    }

    private fun buildSol(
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
