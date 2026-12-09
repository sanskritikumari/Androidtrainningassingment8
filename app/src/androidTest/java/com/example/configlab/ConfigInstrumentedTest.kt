package com.example.configlab

import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * Runs inside the installed freeDebug app on the emulator and checks that the Gradle settings and
 * the manifest really reached the device. CI runs it on API 24 (= minSdk) and API 34 (= targetSdk).
 */
@RunWith(AndroidJUnit4::class)
class ConfigInstrumentedTest {

    @get:Rule val name = TestName()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val inspector = ConfigInspector(ctx)
    private val sdk = Build.VERSION.SDK_INT
    private val log = StringBuilder()

    private fun note(s: String) { log.appendLine("  $s") }
    private fun value(rows: List<Info>, key: String) = rows.first { it.key == key }.value

    @After fun save() {
        runCatching {
            TestStorage().openOutputFile("results/api${sdk}_${name.methodName}.txt")
                .use { it.write("[API $sdk] ${name.methodName}: PASSED\n$log".toByteArray()) }
        }
    }

    @Test fun buildVariantValues() {
        assertEquals("free", BuildConfig.FLAVOR)
        assertEquals("debug", BuildConfig.BUILD_TYPE)
        assertEquals("com.example.configlab.free.debug", BuildConfig.APPLICATION_ID)
        assertEquals(BuildConfig.APPLICATION_ID, ctx.packageName)          // flavor + build-type suffixes
        assertEquals("1.2.0-debug", BuildConfig.VERSION_NAME)
        assertEquals(3, BuildConfig.VERSION_CODE)
        assertEquals(false, BuildConfig.IS_PRO)
        assertEquals(3, BuildConfig.MAX_PROJECTS)
        assertEquals("http://10.0.2.2:8080/", BuildConfig.API_BASE_URL)   // debug overrides defaultConfig
        assertEquals("ConfigLab Debug", ctx.getString(R.string.app_name))  // resValue from the build type
        assertEquals("Free edition: up to 3 projects", ctx.getString(R.string.tier_description)) // src/free/res
        inspector.build().forEach { note("${it.label} = ${it.value}") }
    }

    @Test fun sdkLevels() {
        val ai = ctx.applicationInfo
        assertEquals(24, ai.minSdkVersion)
        assertEquals(34, ai.targetSdkVersion)
        if (sdk >= 31) assertEquals(34, ai.compileSdkVersion)
        assertTrue("device is at least minSdk", sdk >= 24)
        inspector.sdk().forEach { note("${it.label} = ${it.value}") }
    }

    @Test fun permissionsAndProtectionLevels() {
        val perms = inspector.permissions().associateBy { ConfigRules.shortName(it.name) }
        assertEquals("normal", perms.getValue("INTERNET").protection)
        assertTrue("normal permission granted at install", perms.getValue("INTERNET").granted)
        assertTrue(perms.getValue("ACCESS_NETWORK_STATE").granted)
        assertEquals("dangerous", perms.getValue("CAMERA").protection)
        assertEquals("dangerous", perms.getValue("RECORD_AUDIO").protection)
        assertEquals("dangerous", perms.getValue("ACCESS_FINE_LOCATION").protection)

        val notif = perms.getValue("POST_NOTIFICATIONS")
        if (sdk >= 33) assertEquals("dangerous", notif.protection)
        else assertEquals("not on this Android", notif.protection)
        assertEquals(sdk >= 33, notif.appliesHere)
        assertEquals(sdk <= 32, perms.getValue("READ_EXTERNAL_STORAGE").appliesHere)

        perms.values.forEach { note("${ConfigRules.shortName(it.name).padEnd(28)} ${it.protection.padEnd(20)} ${it.sdkRange.padEnd(14)} " +
            "applies=${it.appliesHere} granted=${it.granted}") }
        note("PackageManager.requestedPermissions on this device: " +
            inspector.requestedByPackageManager().joinToString { ConfigRules.shortName(it) })
    }

    @Test fun hardwareFeatures() {
        val f = inspector.features().associateBy { it.name }
        assertTrue(f.getValue("android.hardware.sensor.accelerometer").required)
        assertFalse(f.getValue("android.hardware.camera.any").required)
        assertFalse(f.getValue("android.hardware.camera").required)
        assertFalse(f.getValue("android.hardware.touchscreen").required)
        assertTrue(f.keys.any { it.startsWith("OpenGL ES 2.0") })
        assertTrue("required feature present on this device", f.getValue("android.hardware.sensor.accelerometer").available)
        f.values.forEach { note("${it.name.padEnd(40)} ${if (it.required) "required" else "optional"}  present=${it.available}") }
    }

    @Test fun sensorsDeliverData() {
        val sensors = inspector.sensors()
        assertTrue(sensors.isNotEmpty())
        val sm = ctx.getSystemService(SensorManager::class.java)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!!
        val latch = CountDownLatch(1)
        var values = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { values = e.values.copyOf(); latch.countDown() }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_NORMAL)
        val got = latch.await(10, TimeUnit.SECONDS)
        sm.unregisterListener(listener)
        assertTrue("accelerometer event arrived", got)
        val g = sqrt(values.map { it * it }.sum())
        assertTrue("gravity ≈ 9.8 m/s² (was $g)", g in 5f..15f)
        note("accelerometer: x=%.2f y=%.2f z=%.2f |g|=%.2f".format(values[0], values[1], values[2], g))
        note("${sensors.size} sensors: " + sensors.joinToString { it.type })
    }

    @Test fun manifestApplicationAndActivity() {
        val m = inspector.manifest()
        assertEquals("true", value(m, "activity_exported"))
        assertEquals("singleTop", value(m, "launch_mode"))
        assertTrue(value(m, "config_changes").contains("orientation"))
        assertTrue(value(m, "config_changes").contains("screenSize"))
        assertEquals("adjustResize", value(m, "soft_input"))
        assertEquals("true", value(m, "allow_backup"))
        assertEquals("true", value(m, "supports_rtl"))
        assertEquals("false", value(m, "cleartext_flag"))
        assertEquals("true", value(m, "nsc_emulator_host"))     // src/debug network_security_config
        assertEquals("false", value(m, "nsc_example"))
        assertEquals("debug-key-000", value(m, "api_key"))      // manifestPlaceholders per build type
        assertEquals("MainActivity", value(m, "deep_link"))
        m.forEach { note("${it.label} = ${it.value}") }
    }
}
