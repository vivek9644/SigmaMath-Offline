package com.sigmamath.solver.lens

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.sigmamath.solver.core.util.Logger
import java.util.Locale
import kotlin.math.abs

/**
 * Layer 2 (L2) Input Intelligence Layer:
 * 1. FrameDiffEngine: Perceptual luminance diff to skip OCR on identical/unchanged screens (saves ~85% CPU & battery).
 * 2. ThrottlingCoordinator: Restricts OCR scans to max 2 calls per second (>= 500ms).
 * 3. SensitiveClipboardFilter: Regex mathematical extraction with OTP/Password sanitization and sensitive flag checks.
 * 4. SensitiveAppManager: Package-based auto-hiding for banking, payment, and DRM apps.
 * 5. OEMAutoStartHelper: Deep links to Xiaomi, Oppo, Vivo, Samsung battery/autostart settings.
 */

object InputIntelligenceManager {
    private const val TAG = "InputIntelligence"

    // ==========================================
    // 1. FRAME-DIFF ENGINE (Perceptual Hash / Downsample Diff)
    // ==========================================
    class FrameDiffEngine(private val changeThreshold: Float = 0.05f) {
        private var lastSample: ByteArray? = null
        private val sampleWidth = 32
        private val sampleHeight = 32

        /**
         * Checks if the current bitmap frame differs significantly from the previous frame.
         * Returns true if OCR should be triggered, false if screen content is virtually identical.
         */
        fun shouldTriggerOCR(bitmap: Bitmap): Boolean {
            try {
                val currentSample = downsampleToLuminance(bitmap, sampleWidth, sampleHeight)
                val previous = lastSample

                if (previous == null) {
                    lastSample = currentSample
                    return true
                }

                // Compute mean absolute luminance difference
                var diffCount = 0
                val totalPixels = sampleWidth * sampleHeight
                for (i in 0 until totalPixels) {
                    val diff = abs(currentSample[i].toInt() - previous[i].toInt())
                    if (diff > 18) { // noticeable pixel change threshold
                        diffCount++
                    }
                }

                val diffRatio = diffCount.toFloat() / totalPixels
                val shouldTrigger = diffRatio >= changeThreshold

                if (shouldTrigger) {
                    lastSample = currentSample
                }
                return shouldTrigger
            } catch (e: Exception) {
                Logger.e("Frame diff calculation error, defaulting to scan", e, TAG)
                return true
            }
        }

        fun reset() {
            lastSample = null
        }

        private fun downsampleToLuminance(src: Bitmap, targetW: Int, targetH: Int): ByteArray {
            val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, false)
            val pixels = IntArray(targetW * targetH)
            scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            if (scaled != src && !scaled.isRecycled) {
                scaled.recycle()
            }

            val luminance = ByteArray(pixels.size)
            for (i in pixels.indices) {
                val color = pixels[i]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                // Standard luma formula: 0.299R + 0.587G + 0.114B
                luminance[i] = ((r * 299 + g * 587 + b * 114) / 1000).toByte()
            }
            return luminance
        }
    }

    // ==========================================
    // 2. THROTTLING COORDINATOR
    // ==========================================
    class ThrottlingCoordinator(private val minIntervalMs: Long = 500L) {
        private var lastScanTimestamp: Long = 0L

        @Synchronized
        fun canExecuteScan(): Boolean {
            val now = SystemClock.elapsedRealtime()
            return if (now - lastScanTimestamp >= minIntervalMs) {
                lastScanTimestamp = now
                true
            } else {
                false
            }
        }

        fun getRemainingCooldownMs(): Long {
            val elapsed = SystemClock.elapsedRealtime() - lastScanTimestamp
            return (minIntervalMs - elapsed).coerceAtLeast(0L)
        }
    }

    // ==========================================
    // 3. SENSITIVE CLIPBOARD FILTER
    // ==========================================
    object SensitiveClipboardFilter {
        // Unambiguous math symbols (excluding plain '-' and '/' which appear constantly in English prose like "Offline-First" or "PDFs/web")
        private val strongMathOperatorsRegex = Regex("""[+*^=≤≥≠√π∫∑%×÷]""")
        private val equationStructureRegex = Regex("""(?<![a-zA-Z])[a-zA-Z]\s*[=+\-*/^]\s*\d|\d\s*[+\-*/^=×÷]\s*\d|\d\s*[+\-*/^=×÷]\s*[a-zA-Z](?![a-zA-Z])""")
        private val latexKeywordRegex = Regex("""\\(frac|sqrt|sum|int|sin|cos|tan|log|lim|alpha|beta|theta)""")

        // Sensitive pattern blacklists (OTP, Card numbers, Passwords)
        private val otpRegex = Regex("""^\b\d{4,8}\b$""")
        private val creditCardRegex = Regex("""^\b(?:\d[ -]*?){13,19}\b$""")
        private val sensitiveKeywords = listOf("password", "otp", "pin", "cvv", "cvc", "token", "secret", "passcode", "auth")

        fun sanitizeAndExtractMath(clipboardManager: ClipboardManager): String? {
            val clip = clipboardManager.primaryClip ?: return null
            if (clip.itemCount == 0) return null

            // 1. Android 13+ (API 33+) EXTRA_IS_SENSITIVE check
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val description: ClipDescription? = clip.description
                if (description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true) {
                    Logger.d("Skipping clipboard item marked as EXTRA_IS_SENSITIVE", TAG)
                    return null
                }
            }

            val rawText = clip.getItemAt(0).text?.toString()?.trim() ?: return null
            return if (isSafeMathExpression(rawText)) rawText else null
        }

        fun isSafeMathExpression(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.length !in 2..300) return false

            val lower = trimmed.lowercase(Locale.ROOT)
            // 2. Reject sensitive keywords
            if (sensitiveKeywords.any { lower.contains(it) }) {
                return false
            }

            // 3. Reject plain OTPs and credit card sequences
            if (otpRegex.matches(trimmed) || creditCardRegex.matches(trimmed)) {
                return false
            }

            // 4. Must possess genuine mathematical structure — never trigger on hyphenated UI prose ("Offline-First", "Auto-Fill")
            if (EquationNormalizer.isLikelyMathExpression(trimmed)) return true
            if (latexKeywordRegex.containsMatchIn(trimmed)) return true

            val hasDigits = trimmed.any { it.isDigit() || it in '\u0966'..'\u096F' }
            if (equationStructureRegex.containsMatchIn(trimmed)) return true
            if (hasDigits && strongMathOperatorsRegex.containsMatchIn(trimmed)) return true

            return false
        }
    }

    // ==========================================
    // 4. SENSITIVE APP MANAGER (Banking, AI/Integrity, Govt/Teacher & DRM Shield)
    // ==========================================
    object SensitiveAppManager {
        private val sensitiveExactPackages = setOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay (Tez)
            "com.phonepe.app",                       // PhonePe
            "net.one97.paytm",                       // Paytm
            "in.org.npci.upiapp",                    // BHIM UPI
            "cris.org.in.prs.ima",                   // IRCTC
            "com.sbi.lotusintouch",                  // YONO SBI
            "com.axis.mobile",                       // Axis Mobile
            "com.icicibank.mobile",                  // iMobile Pay
            "com.hdfcbank.netbanking",               // HDFC Bank MobileBanking
            "com.bankofbaroda.mconnect",             // BoB World
            "com.netflix.mediaclient",               // Netflix (DRM Protection)
            "com.amazon.mShop.android.shopping",     // Amazon
            "com.openai.chatgpt",                    // ChatGPT (Play Integrity / Anti-Overlay)
            "com.digilocker.android",                // DigiLocker
            "in.gov.uidai.mAadhaarPlus",             // mAadhaar
            "in.gov.umang.negd.g2c",                 // UMANG
            "com.nic.mparivahan",                    // mParivahan
            "in.gov.diksha.app",                     // DIKSHA
            "com.eshikshakosh.bihar",                // e-Shikshakosh
            "in.gov.bihar.eshikshakosh",             // e-Shikshakosh Govt
            "com.nic.hamareshikshak",                // Hamare Shikshak
            "in.gov.mp.hamareshikshak",              // Hamare Shikshak MP
            "in.gov.mp.mshikshamitra"                // mShikshaMitra
        )

        private val sensitivePackageTokens = listOf(
            "authenticator",
            "keepass",
            "bitwarden",
            "1password",
            "lastpass",
            ".bank",
            "banking",
            "paytm",
            "gpay",
            "phonepe",
            "bhim",
            "yono",
            "netbanking",
            "chatgpt",
            "openai",
            "shikshak",
            "shiksha",
            "prerna",
            "diksha",
            "digilocker",
            "aadhaar",
            "uidai",
            "umang",
            "parivahan",
            ".gov.",
            ".nic.",
            "gov.in",
            "nic.in",
            "proctor",
            "attendance",
            "incometax",
            "epfo"
        )

        private val transientSystemTokens = listOf(
            "systemui",
            "inputmethod",
            "keyboard",
            "gboard",
            "swiftkey",
            "honeyboard",
            "permissioncontroller",
            "packageinstaller"
        )

        fun isSensitivePackage(packageName: String?): Boolean {
            if (packageName.isNullOrBlank()) return false
            val lower = packageName.lowercase(Locale.ROOT)
            if (sensitiveExactPackages.contains(lower)) return true
            return sensitivePackageTokens.any { token -> lower.contains(token) }
        }

        /**
         * Identifies transient system overlays (status bar, volume HUD, soft keyboard, permission dialogs)
         * that should NOT clear an active sensitive-app overlay shield.
         */
        fun isTransientSystemPackage(packageName: String?): Boolean {
            if (packageName.isNullOrBlank()) return true
            val lower = packageName.lowercase(Locale.ROOT)
            if (lower == "android" || lower == "com.android.systemui") return true
            return transientSystemTokens.any { token -> lower.contains(token) }
        }
    }

    // ==========================================
    // 5. OEM AUTO-START & BATTERY HELPER
    // ==========================================
    object OEMAutoStartHelper {
        private val oemAutoStartComponents = mapOf(
            "xiaomi" to ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            "redmi" to ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            "poco" to ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            "oppo" to ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            "realme" to ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            "vivo" to ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            "iqoo" to ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            "samsung" to ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
            "huawei" to ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            "honor" to ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
        )

        fun hasOEMAutoStartSupport(): Boolean {
            val manufacturer = getDeviceManufacturer()
            return oemAutoStartComponents.keys.any { manufacturer.contains(it) }
        }

        fun getDeviceManufacturer(): String = Build.MANUFACTURER.lowercase(Locale.ROOT)

        fun isBatteryOptimizationIgnored(context: Context): Boolean {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }

        fun createIgnoreBatteryOptimizationsIntent(context: Context): Intent {
            return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun openBatterySettings(context: Context): Boolean {
            return try {
                context.startActivity(createIgnoreBatteryOptimizationsIntent(context))
                true
            } catch (e: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                    true
                } catch (ex: Exception) {
                    Logger.w("Failed to open battery settings: ${ex.message}", TAG)
                    false
                }
            }
        }

        fun openOEMAutoStartSettings(context: Context): Boolean {
            val manufacturer = getDeviceManufacturer()
            for ((key, component) in oemAutoStartComponents) {
                if (manufacturer.contains(key)) {
                    try {
                        val intent = Intent().apply {
                            this.component = component
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        return true
                    } catch (e: Exception) {
                        Logger.w("Failed to open OEM autostart for $manufacturer: ${e.message}", TAG)
                    }
                }
            }
            return false
        }
    }
}
