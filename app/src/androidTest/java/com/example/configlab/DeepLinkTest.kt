package com.example.configlab

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Starts the app through the manifest's <intent-filter> deep link (configlab://open/manifest). */
@RunWith(AndroidJUnit4::class)
class DeepLinkTest {

    @get:Rule val compose = createEmptyComposeRule()
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val sdk = Build.VERSION.SDK_INT

    @Test fun deepLinkOpensManifestTab() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("configlab://open/manifest"))
            .setPackage(instr.targetContext.packageName)
        // The system resolves the URI through the intent-filter, exactly like a link tapped in another app
        val resolved = instr.targetContext.packageManager.queryIntentActivities(intent, 0)
        assertTrue(resolved.single().activityInfo.name.endsWith(".MainActivity"))

        ActivityScenario.launch<MainActivity>(intent).use {
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("content_Manifest").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("value_launch_mode").assertTextEquals("singleTop")
            compose.onNodeWithTag("value_deep_link").assertTextEquals("MainActivity")
            compose.waitForIdle(); Thread.sleep(500)
            runCatching {
                val bmp = instr.uiAutomation.takeScreenshot()
                TestStorage().openOutputFile("screenshots/api${sdk}_11_deep_link_manifest.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                TestStorage().openOutputFile("results/api${sdk}_deepLinkOpensManifestTab.txt").use {
                    it.write("[API $sdk] deepLinkOpensManifestTab: PASSED\n  configlab://open/manifest resolved to MainActivity and opened the Manifest tab\n".toByteArray())
                }
            }
        }
    }
}
