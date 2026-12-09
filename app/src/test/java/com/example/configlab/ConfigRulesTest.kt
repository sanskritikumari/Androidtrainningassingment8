package com.example.configlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRulesTest {

    @Test fun androidVersionNames() {
        assertEquals("7.0 Nougat", ConfigRules.androidVersion(24))   // minSdk
        assertEquals("14", ConfigRules.androidVersion(34))           // targetSdk
        assertEquals("API 99", ConfigRules.androidVersion(99))
    }

    @Test fun permissionVersionRanges() {
        val notif = "android.permission.POST_NOTIFICATIONS"
        assertFalse(ConfigRules.appliesOn(notif, 24))
        assertFalse(ConfigRules.appliesOn(notif, 32))
        assertTrue(ConfigRules.appliesOn(notif, 33))

        val oldStorage = "android.permission.READ_EXTERNAL_STORAGE"       // maxSdkVersion="32"
        assertTrue(ConfigRules.appliesOn(oldStorage, 24))
        assertTrue(ConfigRules.appliesOn(oldStorage, 32))
        assertFalse(ConfigRules.appliesOn(oldStorage, 33))

        assertTrue(ConfigRules.appliesOn("android.permission.CAMERA", 24))
        assertEquals("API 33+", ConfigRules.rangeOf(notif).describe())
        assertEquals("up to API 32", ConfigRules.rangeOf(oldStorage).describe())
        assertEquals("all versions", ConfigRules.rangeOf("android.permission.CAMERA").describe())
    }

    @Test fun runtimePermissionModel() {
        assertTrue(ConfigRules.usesRuntimePermissions(deviceSdk = 24, targetSdk = 34))
        assertFalse(ConfigRules.usesRuntimePermissions(deviceSdk = 22, targetSdk = 34))
        assertFalse(ConfigRules.usesRuntimePermissions(deviceSdk = 34, targetSdk = 22))
    }

    @Test fun protectionLevels() {
        assertEquals("normal", ConfigRules.protectionName(0))
        assertEquals("dangerous", ConfigRules.protectionName(1))
        assertEquals("signature", ConfigRules.protectionName(2))
    }

    @Test fun deviceClassesAndDensity() {
        assertEquals("Phone", ConfigRules.deviceClass(411))
        assertEquals("Small tablet / foldable (sw600dp)", ConfigRules.deviceClass(600))
        assertEquals("Large tablet (sw720dp)", ConfigRules.deviceClass(800))
        assertEquals("mdpi", ConfigRules.densityBucket(160))
        assertEquals("xxhdpi", ConfigRules.densityBucket(420))
        assertEquals("xxxhdpi", ConfigRules.densityBucket(560))
    }

    @Test fun manifestActivityAttributes() {
        assertEquals("singleTop", ConfigRules.launchModeName(1))
        assertEquals(listOf("orientation", "screenSize"), ConfigRules.configChangesNames(0x0080 or 0x0400))
        assertEquals("CAMERA", ConfigRules.shortName("android.permission.CAMERA"))
    }
}
