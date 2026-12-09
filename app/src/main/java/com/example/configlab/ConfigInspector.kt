package com.example.configlab

import android.Manifest
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.security.NetworkSecurityPolicy
import androidx.core.content.ContextCompat

data class Info(val key: String, val label: String, val value: String)

data class PermissionState(
    val name: String,
    val protection: String,          // normal / dangerous / … or "not on this Android"
    val sdkRange: String,
    val appliesHere: Boolean,
    val granted: Boolean
) {
    val isRuntime get() = protection == "dangerous"
    val canRequest get() = isRuntime && appliesHere && !granted
}

data class FeatureState(val name: String, val required: Boolean, val available: Boolean)

data class SensorState(val name: String, val type: String, val vendor: String)

/** Reads the app's own build and manifest settings back from the system at run time. */
class ConfigInspector(private val context: Context) {

    private val pm = context.packageManager
    private val pkg = context.packageName

    @Suppress("DEPRECATION")
    @SuppressLint("WrongConstant")
    private fun packageInfo(flags: Int): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageInfo(pkg, flags)

    private val appInfo: ApplicationInfo get() = context.applicationInfo

    // ------------------------------------------------------------------ build settings
    fun build(): List<Info> {
        val pi = packageInfo(0)
        @Suppress("DEPRECATION")
        val versionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        return listOf(
            Info("application_id", "applicationId", BuildConfig.APPLICATION_ID),
            Info("package_name", "Installed package", pkg),
            Info("namespace", "namespace (R / BuildConfig package)", BuildConfig::class.java.`package`!!.name),
            Info("flavor", "Product flavor", BuildConfig.FLAVOR),
            Info("build_type", "Build type", BuildConfig.BUILD_TYPE),
            Info("variant", "Build variant", BuildConfig.FLAVOR + BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercase() }),
            Info("debuggable", "Debuggable", "${appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0}"),
            Info("version_name", "versionName", pi.versionName ?: "-"),
            Info("version_code", "versionCode", "$versionCode"),
            Info("api_base_url", "BuildConfig.API_BASE_URL", BuildConfig.API_BASE_URL),
            Info("is_pro", "BuildConfig.IS_PRO", "${BuildConfig.IS_PRO}"),
            Info("max_projects", "BuildConfig.MAX_PROJECTS", "${BuildConfig.MAX_PROJECTS}"),
            Info("app_name", "@string/app_name (resValue)", context.getString(R.string.app_name)),
            Info("tier_description", "@string/tier_description (flavor res)", context.getString(R.string.tier_description)),
            Info("languages", "resourceConfigurations", "en, hi → " + context.getString(R.string.greeting))
        )
    }

    // ------------------------------------------------------------------ SDK levels
    fun sdk(): List<Info> = listOf(
        Info("compile_sdk", "compileSdk",
            if (Build.VERSION.SDK_INT >= 31) "${appInfo.compileSdkVersion}" else "34 (readable only on Android 12+)"),
        Info("min_sdk", "minSdk", "${appInfo.minSdkVersion} (Android ${ConfigRules.androidVersion(appInfo.minSdkVersion)})"),
        Info("target_sdk", "targetSdk", "${appInfo.targetSdkVersion} (Android ${ConfigRules.androidVersion(appInfo.targetSdkVersion)})"),
        Info("device_sdk", "This device", "${Build.VERSION.SDK_INT} (Android ${ConfigRules.androidVersion(Build.VERSION.SDK_INT)})"),
        Info("runtime_permissions", "Runtime permission model",
            if (ConfigRules.usesRuntimePermissions(Build.VERSION.SDK_INT, appInfo.targetSdkVersion)) "yes (API 23+)" else "no, install-time")
    )

    // ------------------------------------------------------------------ target device
    fun device(): List<Info> {
        val c = context.resources.configuration
        val dm = context.resources.displayMetrics
        val uiType = when (c.uiMode and Configuration.UI_MODE_TYPE_MASK) {
            Configuration.UI_MODE_TYPE_TELEVISION -> "TV"
            Configuration.UI_MODE_TYPE_WATCH -> "Watch"
            Configuration.UI_MODE_TYPE_CAR -> "Car"
            Configuration.UI_MODE_TYPE_DESK -> "Desk"
            else -> "Normal (phone/tablet)"
        }
        val uiModeManager = context.getSystemService(UiModeManager::class.java)
        return listOf(
            Info("manufacturer", "Manufacturer / model", "${Build.MANUFACTURER} ${Build.MODEL}"),
            Info("abis", "Supported ABIs", Build.SUPPORTED_ABIS.joinToString()),
            Info("screen_dp", "Screen (dp)", "${c.screenWidthDp} × ${c.screenHeightDp}"),
            Info("smallest_width", "Smallest width", "${c.smallestScreenWidthDp} dp"),
            Info("device_class", "Device class", ConfigRules.deviceClass(c.smallestScreenWidthDp)),
            Info("density", "Density", "${dm.densityDpi} dpi → ${ConfigRules.densityBucket(dm.densityDpi)}"),
            Info("orientation", "Orientation", if (c.orientation == Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait"),
            Info("ui_mode", "UI mode", "$uiType (night=${uiModeManager?.nightMode})"),
            Info("locale", "Locale", c.locales[0].toLanguageTag()),
            Info("touch", "Touchscreen", "${pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)}")
        )
    }

    // ------------------------------------------------------------------ permissions
    fun permissions(): List<PermissionState> {
        val pi = packageInfo(PackageManager.GET_PERMISSIONS)
        val names = pi.requestedPermissions?.toList().orEmpty()
        // Show every permission written in the manifest, even ones this Android version drops (maxSdkVersion)
        val declared = (DECLARED + names).distinct()
        return declared.map { name ->
            val protection = try {
                @Suppress("DEPRECATION")
                ConfigRules.protectionName(pm.getPermissionInfo(name, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
            } catch (e: PackageManager.NameNotFoundException) {
                "not on this Android"
            }
            PermissionState(
                name = name,
                protection = protection,
                sdkRange = ConfigRules.rangeOf(name).describe(),
                appliesHere = ConfigRules.appliesOn(name, Build.VERSION.SDK_INT) && protection != "not on this Android",
                granted = ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
            )
        }
    }

    fun requestedByPackageManager(): List<String> =
        packageInfo(PackageManager.GET_PERMISSIONS).requestedPermissions?.toList().orEmpty()

    // ------------------------------------------------------------------ features
    fun features(): List<FeatureState> {
        val pi = packageInfo(PackageManager.GET_CONFIGURATIONS)
        return pi.reqFeatures.orEmpty().map { f ->
            val name = f.name ?: "OpenGL ES ${glVersion(f.reqGlEsVersion)}"
            FeatureState(
                name = name,
                required = f.flags and FeatureInfo.FLAG_REQUIRED != 0,
                available = if (f.name == null) true else pm.hasSystemFeature(f.name)
            )
        }
    }

    private fun glVersion(v: Int) = "${v shr 16}.${v and 0xffff}"

    // ------------------------------------------------------------------ sensors
    fun sensors(): List<SensorState> {
        val sm = context.getSystemService(SensorManager::class.java)
        return sm.getSensorList(Sensor.TYPE_ALL).map {
            SensorState(it.name, it.stringType.substringAfterLast('.'), it.vendor)
        }
    }

    // ------------------------------------------------------------------ manifest
    @Suppress("DEPRECATION")
    fun manifest(): List<Info> {
        val activity: ActivityInfo = pm.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        val meta = pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA).metaData
        val nsc = NetworkSecurityPolicy.getInstance()
        val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("configlab://open/permissions")).setPackage(pkg)
        val handler = pm.queryIntentActivities(deepLink, 0).firstOrNull()?.activityInfo?.name?.substringAfterLast('.')
        return listOf(
            Info("activity_exported", "MainActivity exported", "${activity.exported}"),
            Info("launch_mode", "launchMode", ConfigRules.launchModeName(activity.launchMode)),
            Info("config_changes", "configChanges", ConfigRules.configChangesNames(activity.configChanges).joinToString("|")),
            Info("soft_input", "windowSoftInputMode", if (activity.softInputMode and 0xf0 == 0x10) "adjustResize" else "0x${Integer.toHexString(activity.softInputMode)}"),
            Info("allow_backup", "allowBackup", "${appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0}"),
            Info("supports_rtl", "supportsRtl", "${appInfo.flags and ApplicationInfo.FLAG_SUPPORTS_RTL != 0}"),
            Info("cleartext_flag", "usesCleartextTraffic", "${appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0}"),
            Info("nsc_emulator_host", "HTTP to 10.0.2.2 allowed (NSC)", "${nsc.isCleartextTrafficPermitted("10.0.2.2")}"),
            Info("nsc_example", "HTTP to example.com allowed (NSC)", "${nsc.isCleartextTrafficPermitted("example.com")}"),
            Info("api_key", "meta-data API_KEY (placeholder)", meta?.getString("com.example.configlab.API_KEY") ?: "-"),
            Info("deep_link", "configlab://open/… handled by", handler ?: "nobody"),
            Info("file_provider", "FileProvider authority", "$pkg.fileprovider")
        )
    }

    companion object {
        /** Everything the manifest asks for, in the order it is written there. */
        val DECLARED = listOf(
            Manifest.permission.INTERNET,
            Manifest.permission.ACCESS_NETWORK_STATE,
            Manifest.permission.VIBRATE,
            "android.permission.HIGH_SAMPLING_RATE_SENSORS",
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            "android.permission.ACTIVITY_RECOGNITION",
            "android.permission.POST_NOTIFICATIONS",
            Manifest.permission.READ_EXTERNAL_STORAGE,
            "android.permission.READ_MEDIA_IMAGES"
        )
    }
}
