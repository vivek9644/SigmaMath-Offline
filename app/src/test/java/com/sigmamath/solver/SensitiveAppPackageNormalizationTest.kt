package com.sigmamath.solver

import com.sigmamath.solver.lens.InputIntelligenceManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveAppPackageNormalizationTest {

    @Test
    fun mixedCaseExactPackageEntriesMatchAfterNormalization() {
        val shield = InputIntelligenceManager.SensitiveAppManager

        assertTrue(shield.isSensitivePackage("com.sbi.SBIFreedomPlus"))
        assertTrue(shield.isSensitivePackage("com.sbi.sbifreedomplus"))
        assertTrue(shield.isSensitivePackage("com.Version1"))
        assertTrue(shield.isSensitivePackage("com.version1"))
        assertTrue(shield.isSensitivePackage("com.amazon.mShop.android.shopping"))
        assertTrue(shield.isSensitivePackage("com.amazon.mshop.android.shopping"))
        assertTrue(shield.isSensitivePackage("in.gov.uidai.mAadhaarPlus"))
    }

    @Test
    fun normalizationDoesNotBroadenMatchingToUnlistedPackages() {
        val shield = InputIntelligenceManager.SensitiveAppManager

        assertFalse(shield.isSensitivePackage("com.example.shopping"))
        assertFalse(shield.isSensitivePackage("com.example.bankdemo"))
        assertFalse(shield.isSensitivePackage("com.android.chrome"))
        assertFalse(shield.isSensitivePackage(null))
        assertFalse(shield.isSensitivePackage(""))
    }
}
