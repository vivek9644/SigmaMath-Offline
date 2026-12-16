package com.sigmamath.solver

import android.view.accessibility.AccessibilityNodeInfo
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.sigmamath.solver.core.util.MathOcrProcessor
import com.sigmamath.solver.data.engine.SmartMathEngine
import com.sigmamath.solver.data.model.MathSolution
import com.sigmamath.solver.data.model.SolutionStep
import com.sigmamath.solver.domain.usecase.MathValidationStatus
import com.sigmamath.solver.domain.usecase.SolveMathUseCase
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.SmartLensAccessibilityService
import com.sigmamath.solver.ui.screens.SafeCameraExecutor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditRemediationVerificationTest {

    private fun findRepoRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "app/src/main/AndroidManifest.xml").exists()) return dir
            dir = dir.parentFile
        }
        return null
    }

    private fun fakeSolution(
        equation: String,
        answer: String,
        category: String = "Algebra",
        steps: List<SolutionStep> = listOf(SolutionStep(1, "Step 1", "Compute", equation))
    ) = MathSolution(
        problem = equation,
        category = category,
        finalAnswer = answer,
        approach = "Direct",
        steps = steps
    )

    // =========================================================================
    // GROUP 2: Sensitive App & Banking Shield + Password Node Screenshot Guard
    // =========================================================================

    @Test
    fun testSensitiveAppManagerMatchesMixedCaseVerifiedPackages() {
        val mustBlock = listOf(
            // Previously bypassed mixed-case exact packages
            "com.sbi.SBIFreedomPlus",
            "com.sbi.sbifreedomplus",
            "COM.SBI.SBIFREEDOMPLUS",
            "com.Version1",
            "com.version1",
            "COM.VERSION1",
            "in.gov.uidai.mAadhaarPlus",
            "IN.GOV.UIDAI.MAADHAARPLUS",
            "com.amazon.mShop.android.shopping",
            "com.amazon.mshop.android.shopping",
            // UPI, banking, password managers, system permission/installer dialogs
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
            "com.snapwork.hdfc",
            "com.icicibank.mobile",
            "com.x8bit.bitwarden",
            "com.agilebits.onepassword",
            "com.google.android.apps.authenticator2",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "  com.sbi.SBIFreedomPlus  "
        )
        for (pkg in mustBlock) {
            assertTrue("Sensitive package '$pkg' must be blocked", InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(pkg))
        }
    }

    @Test
    fun testSensitiveAppManagerAllowsUnrelatedApps() {
        val mustAllow = listOf(
            "com.android.chrome",
            "com.whatsapp",
            "com.google.android.apps.docs",
            "com.adobe.reader",
            "org.wikipedia",
            "com.sigmamath.solver",
            "com.google.android.youtube",
            "com.microsoft.office.word",
            "",
            "   ",
            null
        )
        for (pkg in mustAllow) {
            assertFalse("Unrelated app '$pkg' must not be flagged sensitive", InputIntelligenceManager.SensitiveAppManager.isSensitivePackage(pkg))
        }
    }

    @Test
    fun testContainsVisiblePasswordNodeBlocksVisiblePasswordScreensOnly() {
        val rootVisiblePwd = AccessibilityNodeInfo.obtain().apply {
            isPassword = true
            isVisibleToUser = true
            text = "••••••"
        }
        assertTrue(
            "Visible password node must block screenshot capture",
            SmartLensAccessibilityService.containsVisiblePasswordNode(rootVisiblePwd)
        )

        val rootHiddenPwd = AccessibilityNodeInfo.obtain().apply {
            isPassword = true
            isVisibleToUser = false
        }
        assertFalse(
            "Hidden off-screen password node should not falsely block",
            SmartLensAccessibilityService.containsVisiblePasswordNode(rootHiddenPwd)
        )

        val normalNode = AccessibilityNodeInfo.obtain().apply {
            isPassword = false
            isVisibleToUser = true
            text = "2x + 5 = 15"
        }
        assertFalse(
            "Normal math text node must not be flagged as password",
            SmartLensAccessibilityService.containsVisiblePasswordNode(normalNode)
        )

        assertFalse(SmartLensAccessibilityService.containsVisiblePasswordNode(null))
    }

    // =========================================================================
    // GROUP 3: Mathematical Answer Validation
    // =========================================================================

    @Test
    fun testMathValidationVerifiesCorrectArithmeticAndEquations() {
        val arithmetic = SolveMathUseCase.validateSolution(fakeSolution("2 + 2", "4", "Arithmetic"), "2 + 2")
        assertEquals(MathValidationStatus.VERIFIED, arithmetic.status)
        assertTrue(arithmetic.isVerified && arithmetic.isAccepted)

        val fraction = SolveMathUseCase.validateSolution(fakeSolution("1/2 + 1/3", "5/6", "Fractions"), "1/2 + 1/3")
        assertEquals(MathValidationStatus.VERIFIED, fraction.status)

        val percent = SolveMathUseCase.validateSolution(fakeSolution("20% of 150", "30", "Percentage"), "20% of 150")
        assertEquals(MathValidationStatus.VERIFIED, percent.status)

        val linear = SolveMathUseCase.validateSolution(fakeSolution("2x + 5 = 15", "x = 5", "Linear Equation"), "2x + 5 = 15")
        assertEquals(MathValidationStatus.VERIFIED, linear.status)

        val quadratic = SolveMathUseCase.validateSolution(
            fakeSolution("x^2 - 5x + 6 = 0", "x = 2, x = 3", "Quadratic Equation"),
            "x^2 - 5x + 6 = 0"
        )
        assertEquals(MathValidationStatus.VERIFIED, quadratic.status)

        val system = SolveMathUseCase.validateSolution(
            fakeSolution("x + y = 10, x - y = 2", "x = 6, y = 4", "System of Equations"),
            "x + y = 10, x - y = 2"
        )
        assertEquals(MathValidationStatus.VERIFIED, system.status)
    }

    @Test
    fun testMathValidationRejectsWrongArithmeticAndWrongEquationRoots() {
        val wrongArith = SolveMathUseCase.validateSolution(fakeSolution("2 + 2", "5", "Arithmetic"), "2 + 2")
        assertEquals(MathValidationStatus.INVALID, wrongArith.status)
        assertFalse(SolveMathUseCase.isMathematicallyValid(fakeSolution("2 + 2", "5", "Arithmetic"), "2 + 2"))

        val wrongFraction = SolveMathUseCase.validateSolution(fakeSolution("1/2 + 1/3", "2/5", "Fractions"), "1/2 + 1/3")
        assertEquals(MathValidationStatus.INVALID, wrongFraction.status)

        val wrongPercent = SolveMathUseCase.validateSolution(fakeSolution("20% of 150", "45", "Percentage"), "20% of 150")
        assertEquals(MathValidationStatus.INVALID, wrongPercent.status)

        val wrongLinear = SolveMathUseCase.validateSolution(fakeSolution("2x + 5 = 15", "x = 999", "Linear Equation"), "2x + 5 = 15")
        assertEquals(MathValidationStatus.INVALID, wrongLinear.status)
        assertFalse(SolveMathUseCase.isMathematicallyValid(fakeSolution("2x + 5 = 15", "x = 999", "Linear Equation"), "2x + 5 = 15"))

        val wrongQuadratic = SolveMathUseCase.validateSolution(
            fakeSolution("x^2 - 5x + 6 = 0", "x = 2, x = 99", "Quadratic Equation"),
            "x^2 - 5x + 6 = 0"
        )
        assertEquals(MathValidationStatus.INVALID, wrongQuadratic.status)

        val wrongSystem = SolveMathUseCase.validateSolution(
            fakeSolution("x + y = 10, x - y = 2", "x = 1, y = 1", "System of Equations"),
            "x + y = 10, x - y = 2"
        )
        assertEquals(MathValidationStatus.INVALID, wrongSystem.status)
    }

    @Test
    fun testMathValidationRejectsMalformedTokensWithoutFalsePositivesOnProseWords() {
        // Must reject real NaN / Infinity / Undefined in answer OR steps
        assertEquals(MathValidationStatus.INVALID, SolveMathUseCase.validateSolution(fakeSolution("1/0", "NaN")).status)
        assertEquals(MathValidationStatus.INVALID, SolveMathUseCase.validateSolution(fakeSolution("1/0", "Infinity")).status)
        assertEquals(MathValidationStatus.INVALID, SolveMathUseCase.validateSolution(fakeSolution("1/0", "Undefined")).status)
        assertEquals(MathValidationStatus.INVALID, SolveMathUseCase.validateSolution(fakeSolution("1/0", "अपरिभाषित")).status)

        val badStep = fakeSolution(
            equation = "2 + 2",
            answer = "4",
            steps = listOf(SolutionStep(1, "Step 1", "Result is NaN", "NaN"))
        )
        assertEquals(MathValidationStatus.INVALID, SolveMathUseCase.validateSolution(badStep, "2 + 2").status)

        // Must NOT falsely reject valid words containing substring "nan" (finance, Anand, nanometer)
        val financeWord = fakeSolution(
            equation = "Anand invests in finance at 10% for 2 years on 1000",
            answer = "Finance interest = 200",
            category = "Word Problem"
        )
        val financeRes = SolveMathUseCase.validateSolution(financeWord, financeWord.problem)
        assertEquals(MathValidationStatus.UNVERIFIED, financeRes.status)
        assertTrue(financeRes.isAccepted)
        assertFalse("Word problem must NOT be falsely marked VERIFIED", financeRes.isVerified)

        // Symbolic derivative must be explicitly UNVERIFIED (never falsely VERIFIED)
        val deriv = SmartMathEngine.solve("d/dx(x^3)", "en")
        val derivRes = SolveMathUseCase.validateSolution(deriv, "d/dx(x^3)")
        assertEquals(MathValidationStatus.UNVERIFIED, derivRes.status)
        assertTrue(derivRes.isAccepted)

        // Negative root and ± root verification + sign error rejection
        val negRootOk = SolveMathUseCase.validateSolution(fakeSolution("x + 5 = 2", "x = -3", "Linear Equation"), "x + 5 = 2")
        assertEquals(MathValidationStatus.VERIFIED, negRootOk.status)
        val negRootBad = SolveMathUseCase.validateSolution(fakeSolution("x + 5 = 2", "x = 3", "Linear Equation"), "x + 5 = 2")
        assertEquals(MathValidationStatus.INVALID, negRootBad.status)
        val pmRootOk = SolveMathUseCase.validateSolution(fakeSolution("x^2 - 9 = 0", "x = ± 3", "Quadratic Equation"), "x^2 - 9 = 0")
        assertEquals(MathValidationStatus.VERIFIED, pmRootOk.status)
        val approxFractionOk = SolveMathUseCase.validateSolution(fakeSolution("3x = 1", "x = 1/3 (≈ 0.3333)", "Linear Equation"), "3x = 1")
        assertEquals(MathValidationStatus.VERIFIED, approxFractionOk.status)
    }

    @Test
    fun testCancelledOcrProcessorDiscardsBitmapRecognitionImmediately() {
        val processor = MathOcrProcessor(taskTimeoutMs = 50L)
        processor.close()
        val dummyBitmap = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val result = processor.recognizeBitmap(dummyBitmap)
            assertEquals("Closed/cancelled MathOcrProcessor must discard OCR and return empty string", "", result)
        } finally {
            dummyBitmap.recycle()
        }
    }

    // =========================================================================
    // GROUP 8: OCR Timeout, Lease Safety on Hung Tasks & SafeCameraExecutor
    // =========================================================================

    @Test
    fun testOcrProcessorTaskTimeoutDefersClientCloseUntilInFlightTaskCompletes() {
        val closedCount = AtomicInteger(0)
        val processor = MathOcrProcessor(
            taskTimeoutMs = 80L,
            onClientsClosedForTest = { closedCount.incrementAndGet() }
        )
        val bgWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            // 1. Completed task returns result and releases lease cleanly (run off main thread per GMS Tasks.await contract)
            val immediate = bgWorker.submit<String?> {
                processor.awaitTaskWithLease({ Tasks.forResult("2x + 5 = 15") })
            }.get(5, TimeUnit.SECONDS)
            assertEquals("2x + 5 = 15", immediate)
            assertEquals(0, processor.activeLeaseCountForTest())

            // 2. Hung task times out within bounded duration while retaining lease
            val hungTcs = TaskCompletionSource<String>()
            val startMs = System.currentTimeMillis()
            val timedOutResult = bgWorker.submit<String?> {
                processor.awaitTaskWithLease({ hungTcs.task }, timeoutMs = 80L)
            }.get(5, TimeUnit.SECONDS)
            val elapsedMs = System.currentTimeMillis() - startMs

            assertNull("Timed-out task must return null", timedOutResult)
            assertTrue("Timeout should return promptly (< 2000ms), was ${elapsedMs}ms", elapsedMs < 2000L)
            assertEquals("Lease must remain held while underlying task is still running", 1, processor.activeLeaseCountForTest())

            // 3. Closing processor while hung task is in-flight must NOT close native clients prematurely
            processor.close()
            assertTrue(processor.isProcessorClosed())
            assertEquals("Native clients must not close while in-flight task holds lease", 0, closedCount.get())
            assertFalse("Closed processor must reject new leases", processor.acquireLease())

            // 4. Once hung task completes later, completion listener releases lease and closes native clients once
            hungTcs.setResult("late result")
            val deadline = System.currentTimeMillis() + 1000L
            while (closedCount.get() == 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10)
            }
            assertEquals("Lease must drop to 0 after late task completion", 0, processor.activeLeaseCountForTest())
            assertEquals("Native clients must close once after late task completion", 1, closedCount.get())
        } finally {
            bgWorker.shutdownNow()
        }
    }

    @Test
    fun testSafeCameraExecutorNeverResurrectsAfterShutdown() {
        val executor = SafeCameraExecutor()
        val ranBeforeShutdown = CountDownLatch(1)
        executor.execute { ranBeforeShutdown.countDown() }
        assertTrue("Command before shutdown should run", ranBeforeShutdown.await(2, TimeUnit.SECONDS))

        executor.shutdown()
        assertTrue("Executor must report shutdown", executor.isShutdown)
        assertTrue("Underlying service must stay shut down on getExecutor()", executor.getExecutor().isShutdown)
        assertTrue("isShutdown must remain true after getExecutor()", executor.isShutdown)

        val ranAfterShutdown = AtomicBoolean(false)
        executor.execute { ranAfterShutdown.set(true) }
        Thread.sleep(50)
        assertFalse("Commands submitted after shutdown must not execute", ranAfterShutdown.get())
    }

    // =========================================================================
    // GROUP 7 & 10: Workflow & Disclosure Alignment Checks
    // =========================================================================

    @Test
    fun testReleaseWorkflowHasNoContinueOnErrorAndDisclosuresMatchFeatures() {
        val root = findRepoRoot() ?: return
        val releaseYml = File(root, ".github/workflows/release.yml").readText()
        assertFalse("release.yml must not mask failures with continue-on-error: true", releaseYml.contains("continue-on-error: true"))
        assertTrue("release.yml must run lintDebug", releaseYml.contains(":app:lintDebug"))
        assertTrue("release.yml must verify merged manifests", releaseYml.contains("processReleaseMainManifest/AndroidManifest.xml"))

        val ciYml = File(root, ".github/workflows/ci.yml").readText()
        assertTrue("ci.yml must run lintDebug", ciYml.contains(":app:lintDebug"))
        assertTrue("ci.yml must verify merged debug manifest", ciYml.contains("processDebugMainManifest/AndroidManifest.xml"))

        val htmlFiles = listOf(
            "backend/index.html",
            "backend/privacy-policy.html",
            "backend/terms.html",
            "backend/accessibility-disclosure.html",
            "backend/data-safety.html"
        )
        for (path in htmlFiles) {
            val text = File(root, path).readText()
            assertFalse("$path must not claim unimplemented 2D/3D graphs", text.contains("2D/3D"))
            assertFalse("$path must not claim handwriting recognition pad", text.contains("handwriting recognition", ignoreCase = true))
            assertFalse("$path must not claim हस्तलेखन पहचान", text.contains("हस्तलेखन पहचान"))
        }
    }
}
