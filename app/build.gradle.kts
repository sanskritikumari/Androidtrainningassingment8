plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    // ---- Identity -------------------------------------------------------------------------
    namespace = "com.example.configlab"      // package of the generated R and BuildConfig classes (code side)

    // ---- SDK levels -----------------------------------------------------------------------
    compileSdk = 34                           // APIs the COMPILER knows. Compile-time only, never shipped

    defaultConfig {
        applicationId = "com.example.configlab"   // the app's identity on the device and in Play (install side)
        minSdk = 24                               // lowest Android that can install the app (Android 7.0)
        targetSdk = 34                            // Android behaviour the app has been tested against (Android 14)
        versionCode = 3                           // integer. Must grow with every Play upload
        versionName = "1.2.0"                     // text the user sees

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
        vectorDrawables { useSupportLibrary = true }

        // Ship only these languages (the rest of the libraries' translations are stripped)
        resourceConfigurations += listOf("en", "hi")

        // Values that can differ per variant: code sees BuildConfig.*, the manifest sees ${...}
        buildConfigField("String", "API_BASE_URL", "\"https://api.example.com/\"")
        buildConfigField("long", "BUILD_TIME", "${System.currentTimeMillis()}L")
        manifestPlaceholders["apiKey"] = "prod-key-123"
    }

    // ---- Build types: HOW the app is built (debuggable, shrunk, signed) ---------------------
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"        // can be installed next to the release app
            versionNameSuffix = "-debug"
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080/\"")
            manifestPlaceholders["apiKey"] = "debug-key-000"
            resValue("string", "app_name", "ConfigLab Debug")
        }
        create("staging") {
            initWith(getByName("debug"))          // start from debug…
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            isDebuggable = false                  // …but not debuggable, like a QA build
            buildConfigField("String", "API_BASE_URL", "\"https://staging.example.com/\"")
            manifestPlaceholders["apiKey"] = "staging-key-555"
            resValue("string", "app_name", "ConfigLab Staging")
            matchingFallbacks += listOf("debug")  // libraries without a "staging" type use their debug
        }
        getByName("release") {
            isMinifyEnabled = true                // R8: shrink + obfuscate code
            isShrinkResources = true              // drop unused resources
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "app_name", "ConfigLab")
            // DEMO ONLY so CI can produce an installable APK. A real app uses its own upload key here.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // ---- Product flavors: WHAT is built (different editions of the app) --------------------
    flavorDimensions += "tier"
    productFlavors {
        create("free") {
            dimension = "tier"
            applicationIdSuffix = ".free"
            buildConfigField("boolean", "IS_PRO", "false")
            buildConfigField("int", "MAX_PROJECTS", "3")
        }
        create("pro") {
            dimension = "tier"
            applicationIdSuffix = ".pro"
            versionNameSuffix = "-pro"
            buildConfigField("boolean", "IS_PRO", "true")
            buildConfigField("int", "MAX_PROJECTS", "100")
        }
    }
    // 2 flavors × 3 build types = 6 variants: freeDebug, freeStaging, freeRelease, proDebug, proStaging, proRelease

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true                         // AGP 8 turns BuildConfig off by default
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    lint {
        abortOnError = false                       // report problems, do not fail the build
        checkReleaseBuilds = false
        htmlReport = true
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.test.services:storage:1.5.0")
    androidTestUtil("androidx.test.services:test-services:1.5.0")
}
