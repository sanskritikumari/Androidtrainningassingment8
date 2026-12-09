package com.example.configlab

/** Pure rules (no Android classes) so they can be unit tested on the JVM. */
object ConfigRules {

    fun androidVersion(sdk: Int): String = when (sdk) {
        21 -> "5.0 Lollipop"; 22 -> "5.1 Lollipop"; 23 -> "6.0 Marshmallow"
        24 -> "7.0 Nougat"; 25 -> "7.1 Nougat"; 26 -> "8.0 Oreo"; 27 -> "8.1 Oreo"
        28 -> "9 Pie"; 29 -> "10"; 30 -> "11"; 31 -> "12"; 32 -> "12L"
        33 -> "13"; 34 -> "14"; 35 -> "15"; 36 -> "16"
        else -> "API $sdk"
    }

    /** Android versions on which a permission exists / is requested by this manifest. */
    data class SdkRange(val from: Int = 1, val to: Int = Int.MAX_VALUE) {
        operator fun contains(sdk: Int) = sdk in from..to
        fun describe() = when {
            from > 1 && to < Int.MAX_VALUE -> "API $from–$to"
            from > 1 -> "API $from+"
            to < Int.MAX_VALUE -> "up to API $to"
            else -> "all versions"
        }
    }

    val permissionRanges: Map<String, SdkRange> = mapOf(
        "android.permission.POST_NOTIFICATIONS" to SdkRange(from = 33),
        "android.permission.READ_MEDIA_IMAGES" to SdkRange(from = 33),
        "android.permission.HIGH_SAMPLING_RATE_SENSORS" to SdkRange(from = 31),
        "android.permission.ACTIVITY_RECOGNITION" to SdkRange(from = 29),
        "android.permission.READ_EXTERNAL_STORAGE" to SdkRange(to = 32)       // maxSdkVersion="32"
    )

    fun rangeOf(permission: String) = permissionRanges[permission] ?: SdkRange()
    fun appliesOn(permission: String, sdk: Int) = sdk in rangeOf(permission)

    /** Runtime (ask-the-user) permissions exist since Android 6.0 (API 23). */
    fun usesRuntimePermissions(deviceSdk: Int, targetSdk: Int) = deviceSdk >= 23 && targetSdk >= 23

    /** PermissionInfo base protection level → name. */
    fun protectionName(base: Int) = when (base) {
        0 -> "normal"; 1 -> "dangerous"; 2 -> "signature"; 3 -> "signatureOrSystem"; 4 -> "internal"
        else -> "other($base)"
    }

    /** Device class from the smallest width in dp (the same breakpoints as the sw600dp / sw720dp folders). */
    fun deviceClass(smallestWidthDp: Int) = when {
        smallestWidthDp < 600 -> "Phone"
        smallestWidthDp < 720 -> "Small tablet / foldable (sw600dp)"
        else -> "Large tablet (sw720dp)"
    }

    /** Density bucket the system would pick resources from. */
    fun densityBucket(dpi: Int) = when {
        dpi <= 120 -> "ldpi"; dpi <= 160 -> "mdpi"; dpi <= 240 -> "hdpi"
        dpi <= 320 -> "xhdpi"; dpi <= 480 -> "xxhdpi"; else -> "xxxhdpi"
    }

    /** ActivityInfo.launchMode → name. */
    fun launchModeName(mode: Int) = when (mode) {
        0 -> "standard"; 1 -> "singleTop"; 2 -> "singleTask"; 3 -> "singleInstance"; 4 -> "singleInstancePerTask"
        else -> "unknown($mode)"
    }

    /** ActivityInfo.configChanges bits handled by the activity itself. */
    private val configBits = linkedMapOf(
        0x0080 to "orientation", 0x0400 to "screenSize", 0x0100 to "screenLayout",
        0x0800 to "smallestScreenSize", 0x0020 to "keyboardHidden", 0x0010 to "keyboard",
        0x0004 to "locale", 0x0200 to "uiMode", 0x1000 to "density"
    )
    fun configChangesNames(bits: Int) = configBits.filter { (bit, _) -> bits and bit != 0 }.values.toList()

    fun shortName(permission: String) = permission.substringAfterLast('.')
}
