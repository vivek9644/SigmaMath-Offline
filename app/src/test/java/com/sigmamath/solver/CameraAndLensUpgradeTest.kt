package com.sigmamath.solver

import android.text.InputType
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.core.util.OcrLiveNormalizedBox
import com.sigmamath.solver.lens.SmartLensAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Unit tests verifying the Camera Scanner, OCR Engine, and Smart Lens fixes:
 * 1. Exact inverse FILL_CENTER reticle crop alignment across 20:9, 16:9, and 4:3 screens.
 * 2. Live dual-script (Devanagari Hindi + Latin Math) viewfinder box merging.
 * 3. Pixel-verified horizontal fraction bar detection eliminating Pattern B false positives.
 * 4. Safe Auto-Fill filtering preventing browser URL/search bar overwrite.
 */
class CameraAndLensUpgradeTest {

    // -------------------------------------------------------------------------
    // 1. Exact Reticle Crop Alignment (Inverse FILL_CENTER Projection)
    // -------------------------------------------------------------------------

    @Test
    fun reticleCropProjection_20by9TallPhone_matchesExactFillCenterInverse() {
        // 4:3 upright camera photo (3000 x 4000) displayed on tall 20:9 phone (1080 x 2400)
        val bmpW = 3000
        val bmpH = 4000
        val viewW = 1080
        val viewH = 2400

        val normLeft = 0.06f
        val normTop = 0.24f
        val normRight = 0.94f
        val normBottom = 0.60f

        val crop = MathOcrProcessor.mapViewNormalizedRectToBitmapCrop(
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            viewWidth = viewW,
            viewHeight = viewH,
            viewRectLeft = normLeft,
            viewRectTop = normTop,
            viewRectRight = normRight,
            viewRectBottom = normBottom,
            safetyMarginFraction = 0f
        )

        // Forward FILL_CENTER: scale = max(1080/3000=0.36, 2400/4000=0.6) = 0.6
        // Scaled bitmap width = 1800, offsetX = (1080 - 1800) / 2 = -360
        // viewX = 0.06 * 1080 = 64.8 -> bmpX = (64.8 - (-360)) / 0.6 = 708
        // viewX = 0.94 * 1080 = 1015.2 -> bmpX = (1015.2 + 360) / 0.6 = 2292
        // Note: Naive raw-percentage crop would give 0.06*3000 = 180..2820 (severely off!)
        assertTrue("Expected left near 708, got ${crop.left}", abs(crop.left - 708) <= 2)
        assertTrue("Expected right near 2292, got ${crop.left + crop.width}", abs((crop.left + crop.width) - 2292) <= 2)
        assertTrue("Expected top near 960, got ${crop.top}", abs(crop.top - 960) <= 2)
        assertTrue("Expected height near 1440, got ${crop.height}", abs(crop.height - 1440) <= 2)
    }

    @Test
    fun reticleCropProjection_tablet4by3WideView_cropsVerticallyCorrectly() {
        // 9:16 upright photo (1080 x 1920) on wider 4:3 tablet viewport (1600 x 1200)
        val bmpW = 1080
        val bmpH = 1920
        val viewW = 1600
        val viewH = 1200

        val crop = MathOcrProcessor.mapViewNormalizedRectToBitmapCrop(
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            viewWidth = viewW,
            viewHeight = viewH,
            viewRectLeft = 0.10f,
            viewRectTop = 0.25f,
            viewRectRight = 0.90f,
            viewRectBottom = 0.75f,
            safetyMarginFraction = 0f
        )

        // Forward FILL_CENTER: scale = max(1600/1080=1.48148, 1200/1920=0.625) = 1600/1080
        // Vertical center stays centered at 960px; height visible in viewport = 1200 / (1600/1080) = 810px
        // Reticle spans 50% of viewport height -> 405px of bitmap height centered at 960 (757..1162)
        assertTrue("Expected left near 108, got ${crop.left}", abs(crop.left - 108) <= 2)
        assertTrue("Expected width near 864, got ${crop.width}", abs(crop.width - 864) <= 2)
        assertTrue("Expected top near 757, got ${crop.top}", abs(crop.top - 757) <= 3)
        assertTrue("Expected height near 405, got ${crop.height}", abs(crop.height - 405) <= 3)
    }

    @Test
    fun reticleCropProjection_exactAspectRatioMatch_16by9_preservesBounds() {
        val crop = MathOcrProcessor.mapViewNormalizedRectToBitmapCrop(
            bitmapWidth = 1080,
            bitmapHeight = 1920,
            viewWidth = 1080,
            viewHeight = 1920,
            viewRectLeft = 0.1f,
            viewRectTop = 0.2f,
            viewRectRight = 0.9f,
            viewRectBottom = 0.7f,
            safetyMarginFraction = 0f
        )
        assertEquals(108, crop.left)
        assertEquals(384, crop.top)
        assertEquals(864, crop.width)
        assertEquals(960, crop.height)
    }

    // -------------------------------------------------------------------------
    // 2. Live Dual-Script (Hindi Devanagari + Latin Math) Merging
    // -------------------------------------------------------------------------

    @Test
    fun mergeLiveDualBoxes_devanagariOverridesGarbledOverlappingLatinAndPreservesMath() {
        val garbledLatinOverHindi = OcrLiveNormalizedBox(
            id = "lat_1",
            text = "Rarn ke paas 500",
            left = 0.10f,
            top = 0.20f,
            right = 0.85f,
            bottom = 0.30f,
            isHindiScript = false
        )
        val cleanMathLatin = OcrLiveNormalizedBox(
            id = "lat_2",
            text = "2x + 5 = 15",
            left = 0.15f,
            top = 0.45f,
            right = 0.65f,
            bottom = 0.55f,
            isHindiScript = false
        )
        val hindiBox = OcrLiveNormalizedBox(
            id = "dev_1",
            text = "राम के पास 500 रुपये हैं",
            left = 0.11f,
            top = 0.20f,
            right = 0.84f,
            bottom = 0.31f,
            isHindiScript = true
        )

        val merged = MathOcrProcessor.mergeLiveDualBoxes(
            latinBoxes = listOf(garbledLatinOverHindi, cleanMathLatin),
            devanagariBoxes = listOf(hindiBox)
        )

        assertEquals(2, merged.size)
        assertEquals("राम के पास 500 रुपये हैं", merged[0].text)
        assertTrue(merged[0].isHindiScript)
        assertEquals("2x + 5 = 15", merged[1].text)
        assertFalse(merged[1].isHindiScript)
    }

    @Test
    fun mergeLiveDualBoxes_emptyDevanagariReturnsLatinUntouched() {
        val mathBox = OcrLiveNormalizedBox("m1", "x^2 - 4 = 0", 0.2f, 0.3f, 0.7f, 0.4f, false)
        val merged = MathOcrProcessor.mergeLiveDualBoxes(listOf(mathBox), emptyList())
        assertEquals(1, merged.size)
        assertEquals("x^2 - 4 = 0", merged[0].text)
    }

    // -------------------------------------------------------------------------
    // 3. Pixel-Verified Horizontal Fraction Bar Detection (Pattern B Guard)
    // -------------------------------------------------------------------------

    @Test
    fun horizontalRuleLumaDetector_darkBarOnLightPaper_returnsTrue() {
        val w = 80
        val h = 14
        val luma = IntArray(w * h) { 240 } // bright paper background
        // Draw a 2px-thick dark ink horizontal fraction bar across 75% of the width at rows 6..7
        for (y in 6..7) {
            for (x in 10 until 70) {
                luma[y * w + x] = 35
            }
        }
        assertTrue(MathOcrProcessor.hasHorizontalRuleInLumaGrid(luma, w, h))
    }

    @Test
    fun horizontalRuleLumaDetector_lightChalkBarOnDarkBoard_returnsTrue() {
        val w = 80
        val h = 12
        val luma = IntArray(w * h) { 28 } // dark blackboard background
        // Draw a light chalk horizontal rule at row 5..6 spanning 70% width
        for (y in 5..6) {
            for (x in 12 until 68) {
                luma[y * w + x] = 220
            }
        }
        assertTrue(MathOcrProcessor.hasHorizontalRuleInLumaGrid(luma, w, h))
    }

    @Test
    fun horizontalRuleLumaDetector_blankGapBetweenStackedExpressions_returnsFalse() {
        val w = 80
        val h = 16
        // Plain white paper with minor noise, NO fraction bar
        val luma = IntArray(w * h) { idx -> 242 - (idx % 5) }
        assertFalse(MathOcrProcessor.hasHorizontalRuleInLumaGrid(luma, w, h))
    }

    @Test
    fun horizontalRuleLumaDetector_solidDarkBlock_returnsFalse() {
        val w = 80
        val h = 16
        val luma = IntArray(w * h) { 240 }
        // Solid filled dark block occupying 12 of 16 rows (75% height) -> NOT a thin fraction line
        for (y in 2..13) {
            for (x in 5 until 75) {
                luma[y * w + x] = 30
            }
        }
        assertFalse(MathOcrProcessor.hasHorizontalRuleInLumaGrid(luma, w, h))
    }

    // -------------------------------------------------------------------------
    // 4. Safe Auto-Fill Target Guard (No URL / Search Bar Overwrite)
    // -------------------------------------------------------------------------

    @Test
    fun autoFillGuard_blocksChromeUrlBarEvenWhenFocused() {
        assertTrue(
            SmartLensAccessibilityService.isSearchOrAddressField(
                viewIdResourceName = "com.android.chrome:id/url_bar",
                hintText = "Search or type web address",
                contentDescription = null,
                currentText = "https://math.example.com/quiz",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                topPx = 90,
                screenHeightPx = 2400,
                packageName = "com.android.chrome",
                isExplicitlyFocused = true
            )
        )
    }

    @Test
    fun autoFillGuard_blocksUnfocusedSearchBarsInEnglishAndHindi() {
        assertTrue(
            SmartLensAccessibilityService.isSearchOrAddressField(
                viewIdResourceName = "com.app:id/search_src_text",
                hintText = "Search questions",
                contentDescription = null,
                currentText = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                topPx = 200,
                screenHeightPx = 2400,
                packageName = "com.quiz.app",
                isExplicitlyFocused = false
            )
        )
        assertTrue(
            SmartLensAccessibilityService.isSearchOrAddressField(
                viewIdResourceName = "com.app:id/input_field",
                hintText = "यहाँ खोजें...",
                contentDescription = null,
                currentText = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                topPx = 400,
                screenHeightPx = 2400,
                packageName = "com.quiz.app",
                isExplicitlyFocused = false
            )
        )
    }

    @Test
    fun autoFillGuard_allowsGenuineAnswerAndNumericInputFields() {
        assertFalse(
            SmartLensAccessibilityService.isSearchOrAddressField(
                viewIdResourceName = "com.quiz.app:id/answer_input",
                hintText = "Enter your answer",
                contentDescription = "Math answer box",
                currentText = "",
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
                topPx = 980,
                screenHeightPx = 2400,
                packageName = "com.quiz.app",
                isExplicitlyFocused = false
            )
        )
    }

    @Test
    fun autoFillGuard_blocksTopChromeInputInBrowserWhenUnfocused() {
        assertTrue(
            SmartLensAccessibilityService.isSearchOrAddressField(
                viewIdResourceName = "com.android.chrome:id/custom_bar",
                hintText = "",
                contentDescription = null,
                currentText = "https://example.org",
                inputType = InputType.TYPE_CLASS_TEXT,
                topPx = 110,
                screenHeightPx = 2400,
                packageName = "com.android.chrome",
                isExplicitlyFocused = false
            )
        )
    }
}
