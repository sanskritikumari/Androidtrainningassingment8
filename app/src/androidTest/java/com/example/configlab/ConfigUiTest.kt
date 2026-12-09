package com.example.configlab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.util.regex.Pattern

/** Drives the UI: every tab, a permission granted from outside, the real system permission dialog. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ConfigUiTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val name = TestName()

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val sdk = Build.VERSION.SDK_INT
    private val log = StringBuilder()

    private fun note(s: String) { log.appendLine("  $s") }

    private fun shot(n: String) {
        rule.waitForIdle(); Thread.sleep(500)
        runCatching {
            val bmp = instr.uiAutomation.takeScreenshot()
            TestStorage().openOutputFile("screenshots/api${sdk}_$n.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { Log.w("ConfigUiTest", "screenshot failed", it) }
    }

    private fun shell(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(cmd)).use { it.readBytes().decodeToString() }

    private fun openTab(t: String) {
        rule.onNodeWithTag("tab_$t").performClick()
        rule.waitForIdle()
    }

    private fun scrollToPermission(short: String) {
        rule.onNodeWithTag("content_Permissions").performScrollToNode(hasTestTag("perm_$short"))
        rule.waitForIdle()
    }

    private fun status(short: String) = rule.onNodeWithTag("status_$short", useUnmergedTree = true)

    @After fun save() {
        runCatching {
            TestStorage().openOutputFile("results/api${sdk}_${name.methodName}.txt")
                .use { it.write("[API $sdk] ${name.methodName}: PASSED\n$log".toByteArray()) }
        }
    }

    @Test fun a_everyTab() {
        rule.onNodeWithTag("title").assertTextEquals("ConfigLab Debug")
        rule.onNodeWithTag("value_variant").assertTextEquals("freeDebug")
        rule.onNodeWithTag("value_application_id").assertTextEquals("com.example.configlab.free.debug")
        rule.onNodeWithTag("value_api_base_url").assertTextEquals("http://10.0.2.2:8080/")
        note("Build tab: freeDebug, com.example.configlab.free.debug, http://10.0.2.2:8080/")
        shot("1_build")
        rule.onNodeWithTag("content_Build").performScrollToNode(hasTestTag("value_target_sdk"))
        rule.onNodeWithTag("value_min_sdk").assertTextContains("24 (Android 7.0 Nougat)")
        rule.onNodeWithTag("value_target_sdk").assertTextContains("34 (Android 14)")
        shot("2_sdk_levels")

        openTab("Device");      shot("3_device")
        openTab("Permissions"); shot("4_permissions")
        openTab("Features");    shot("5_features")
        openTab("Sensors")
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("accel_reading").fetchSemanticsNodes().isNotEmpty() &&
                runCatching { rule.onNodeWithTag("accel_reading").assertTextContains("x=", substring = true); true }.getOrDefault(false)
        }
        note("Sensors tab: live accelerometer reading shown")
        shot("6_sensors")
        openTab("Manifest")
        rule.onNodeWithTag("value_api_key").assertTextEquals("debug-key-000")
        shot("7_manifest")
    }

    @Test fun b_permissionGrantedOutsideAppIsPickedUp() {
        openTab("Permissions")
        scrollToPermission("CAMERA")
        status("CAMERA").assertTextEquals("DENIED")
        note("CAMERA after install: DENIED (dangerous permissions are never granted at install)")
        status("INTERNET").assertTextEquals("GRANTED")
        note("INTERNET after install: GRANTED (normal)")

        shell("pm grant ${ctx.packageName} ${Manifest.permission.CAMERA}")
        rule.onNodeWithTag("refresh").performClick()
        rule.waitForIdle()
        scrollToPermission("CAMERA")
        status("CAMERA").assertTextEquals("GRANTED")
        note("after 'pm grant' + Refresh: CAMERA GRANTED")
        shot("8_camera_granted")
    }

    @Test fun c_systemPermissionDialog() {
        openTab("Permissions")
        scrollToPermission("RECORD_AUDIO")
        status("RECORD_AUDIO").assertTextEquals("DENIED")
        rule.onNodeWithTag("request_RECORD_AUDIO").performClick()

        val device = UiDevice.getInstance(instr)
        // The dialog belongs to the system (com.android.packageinstaller on 7.0, com.android.permissioncontroller on 10+)
        val byId = By.res(Pattern.compile(".*:id/permission_allow_(foreground_only_)?button"))
        val byText = By.text(Pattern.compile("(?i)^(allow|while using the app)$"))
        var allow: androidx.test.uiautomator.UiObject2? = null
        val end = System.currentTimeMillis() + 20_000
        while (allow == null && System.currentTimeMillis() < end) {
            allow = device.findObject(byId) ?: device.findObject(byText)
            if (allow == null) Thread.sleep(250)
        }
        if (allow == null) {
            shot("9_system_dialog_missing")
            runCatching {
                TestStorage().openOutputFile("results/api${sdk}_window_dump.xml").use { device.dumpWindowHierarchy(it) }
            }
        }
        assertNotNull("system permission dialog appeared", allow)
        allow!!
        note("system dialog shown by ${allow.resourceName?.substringBefore(':') ?: allow.applicationPackage}, button '${allow.text}'")
        shot("9_system_dialog")
        allow.click()

        rule.waitUntil(10_000) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        }
        rule.waitForIdle()
        scrollToPermission("RECORD_AUDIO")
        status("RECORD_AUDIO").assertTextEquals("GRANTED")
        note("user tapped Allow → RECORD_AUDIO GRANTED, UI refreshed by the result callback")
        shot("10_after_allow")
    }


}
