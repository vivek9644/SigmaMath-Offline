package com.sigmamath.solver

import android.content.Context
import android.speech.RecognizerIntent
import androidx.test.core.app.ApplicationProvider
import com.sigmamath.solver.lens.FloatingOverlayMode
import com.sigmamath.solver.lens.FloatingSmartLensService
import com.sigmamath.solver.lens.FloatingVoiceRecognizer
import com.sigmamath.solver.lens.InputIntelligenceManager
import com.sigmamath.solver.lens.OverlayWindowManager
import com.sigmamath.solver.lens.SensitiveAppShieldController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PracticalUxUpgradeTest {

    private fun findRepoRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "app/src/main/AndroidManifest.xml").exists()) return dir
            dir = dir.parentFile
        }
        return null
    }

    @Test
    fun testSystemVoiceTypingIntentSupportsHindiAndEnglishWithoutForcedOfflinePack() {
        val hiIntent = FloatingVoiceRecognizer.buildSystemVoiceTypingIntent(isHindi = true)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, hiIntent.action)
        assertEquals("hi-IN", hiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("hi-IN", hiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE))
        assertEquals(
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            hiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL)
        )
        assertFalse(
            "Voice typing intent must NOT force EXTRA_PREFER_OFFLINE=true so Hindi works like Gboard",
            hiIntent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        )
        assertFalse(hiIntent.getStringExtra(RecognizerIntent.EXTRA_PROMPT).isNullOrBlank())

        val enIntent = FloatingVoiceRecognizer.buildSystemVoiceTypingIntent(isHindi = false)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, enIntent.action)
        assertEquals("en-IN", enIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(enIntent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
    }

    @Test
    fun testManifestDoesNotDeclareRecordAudioPermission() {
        val root = findRepoRoot() ?: return
        val manifestText = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertFalse(
            "AndroidManifest.xml must not request RECORD_AUDIO after switching to system voice typing",
            manifestText.contains("android.permission.RECORD_AUDIO")
        )
    }

    @Test
    fun testOwnAppOverlayAutoHideBlocksOverlayWithoutFlaggingPackageAsSensitive() {
        val shield = SensitiveAppShieldController()
        assertTrue(shield.isOverlayAllowed(isRunning = true, isHiddenBySensitiveApp = false, isPausedByUser = false, isHiddenInOwnApp = false))
        assertFalse(shield.isOverlayAllowed(isRunning = true, isHiddenBySensitiveApp = false, isPausedByUser = false, isHiddenInOwnApp = true))
        assertFalse(shield.isOverlayAllowed(isRunning = false, isHiddenBySensitiveApp = false, isPausedByUser = false, isHiddenInOwnApp = false))

        assertFalse(
            "SigmaMath own package must remain non-sensitive for Smart Lens tab visibility",
            InputIntelligenceManager.SensitiveAppManager.isSensitivePackage("com.sigmamath.solver")
        )

        val controller = Robolectric.buildService(FloatingSmartLensService::class.java).create()
        try {
            FloatingSmartLensService.setOverlayHiddenInOwnApp(true)
            assertTrue(FloatingSmartLensService.isHiddenInOwnApp)
            FloatingSmartLensService.setOverlayHiddenInOwnApp(false)
            assertFalse(FloatingSmartLensService.isHiddenInOwnApp)
        } finally {
            FloatingSmartLensService.setOverlayHiddenInOwnApp(false)
            controller.destroy()
        }
    }

    @Test
    fun testQuickMenuOverlayDimensionsAccommodateBuiltInNumericAndMathKeypad() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = OverlayWindowManager(context)
        val (w, h) = manager.getDimensionsForMode(FloatingOverlayMode.QUICK_MENU)
        assertTrue("Quick menu width must be positive", w > 0)
        assertTrue(
            "Quick menu height ($h px) must be at least ${manager.dpToPx(440f)} px for numeric keypad",
            h >= manager.dpToPx(440f)
        )
    }
}
