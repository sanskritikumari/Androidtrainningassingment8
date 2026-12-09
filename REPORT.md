# Assignment 8 report: project settings and the manifest

**App:** ConfigLab. It reads back, on the device, every build setting and manifest entry it was built with.
**Repository:** `Androidtrainningassingment8`.

| Part | What was asked | Where it is |
|---|---|---|
| i | Target devices, minimum OS, build settings, "schema" | `app/build.gradle.kts`, `src/debug`, `src/free`, `src/pro`, `.run/`. App tabs **Build** and **Device** |
| ii | Mandatory manifest entries: permissions, hardware/sensor features | `src/main/AndroidManifest.xml`. App tabs **Permissions**, **Features**, **Sensors**, **Manifest** |

**Results (GitHub Actions):**
* All **6 variants** built: free/pro × debug/staging/release.
* **6/6** JVM unit tests passed.
* **10/10** device tests passed on **Android 7.0 (API 24 = minSdk)** and on **Android 14 (API 34 = targetSdk)**.
* Lint: the one error it found (missing Hindi translation) is fixed.

---

## Part i: project settings

### 1. SDK levels: which Android versions the app supports

| Setting | Value | Meaning |
|---|---|---|
| `compileSdk` | 34 | The newest Android APIs the **compiler** knows. Used at build time only and never shipped. Raising it does not change how the app behaves. |
| `minSdk` | 24 (Android 7.0) | The **oldest** Android that can install the app. Play hides the app from older phones. Every API newer than 24 must be guarded with `if (Build.VERSION.SDK_INT >= …)`. |
| `targetSdk` | 34 (Android 14) | The Android **behaviour** the app has been tested against. The system enables new rules (runtime permissions, background limits, notification permission…) once the target reaches their level. Play requires a recent target. |

Rule: `minSdk ≤ targetSdk ≤ compileSdk`.

What CI proved on real emulators (the Build tab and `sdkLevels` test):

| | Android 7.0 emulator | Android 14 emulator |
|---|---|---|
| `minSdkVersion` read from the device | 24 | 24 |
| `targetSdkVersion` | 34 | 34 |
| `compileSdkVersion` | (not readable before Android 12) | 34 |
| Runtime permission model | yes (API 23+) | yes |

Lint still warns *"Not targeting the latest versions of Android"*. API 35 and 36 exist now. Raising `targetSdk` means re-testing against their behaviour changes first.

### 2. Identity and versions

| Setting | Value | Note |
|---|---|---|
| `namespace` | `com.example.configlab` | Package of the generated `R` and `BuildConfig` classes (the **code** side). |
| `applicationId` | `com.example.configlab` + suffixes | The app's **install** identity on the device and in Play. It never changes after publishing. |
| `versionCode` | 3 | Whole number. Must go up with every upload. |
| `versionName` | 1.2.0 (+ suffixes) | Text shown to users. |

### 3. Build types and product flavors = build variants

```
                  debug                     staging                       release
free   com.example.configlab.free.debug  …free.staging                 …free
pro    com.example.configlab.pro.debug   …pro.staging                  …pro
```

| | debug | staging | release |
|---|---|---|---|
| `applicationIdSuffix` / `versionNameSuffix` | `.debug` / `-debug` | `.staging` / `-staging` | none |
| Debuggable | yes | no | no |
| R8 shrink + obfuscate, `shrinkResources` | no | no | **yes** |
| `BuildConfig.API_BASE_URL` | `http://10.0.2.2:8080/` (the emulator's host machine) | `https://staging.example.com/` | `https://api.example.com/` |
| `manifestPlaceholders["apiKey"]` → `<meta-data>` | `debug-key-000` | `staging-key-555` | `prod-key-123` |
| `resValue app_name` | ConfigLab Debug | ConfigLab Staging | ConfigLab |
| Network security config | `src/debug/res/xml/…` allows HTTP **only** to 10.0.2.2 | main: HTTPS only | main: HTTPS only |

| Flavor (dimension `tier`) | free | pro |
|---|---|---|
| `applicationIdSuffix` / `versionNameSuffix` | `.free` / none | `.pro` / `-pro` |
| `BuildConfig.IS_PRO` / `MAX_PROJECTS` | false / 3 | true / 100 |
| Flavor resources | `src/free/res/values/flavor.xml` | `src/pro/res/values/flavor.xml` |

Other settings used:
* `resourceConfigurations += en, hi`: ship only English and Hindi (`values-hi/`).
* `buildFeatures.buildConfig = true`: AGP 8 no longer generates `BuildConfig` unless asked.
* `matchingFallbacks` lets `staging` use a library's `debug` build.
* `lint { abortOnError = false }` reports problems without failing the build.
* Java/Kotlin 17.

**What CI measured in the 6 built APKs** (`aapt2 dump badging`):

| APK | Package | versionName | Label | Debuggable | Size |
|---|---|---|---|---|---|
| free-debug | com.example.configlab.free.debug | 1.2.0-debug | ConfigLab Debug | ✓ | 8,124 KB |
| free-staging | com.example.configlab.free.staging | 1.2.0-staging | ConfigLab Staging | | 5,404 KB |
| free-release | com.example.configlab.free | 1.2.0 | ConfigLab | | **720 KB** |
| pro-debug | com.example.configlab.pro.debug | 1.2.0-pro-debug | ConfigLab Debug | ✓ | 8,124 KB |
| pro-staging | com.example.configlab.pro.staging | 1.2.0-pro-staging | ConfigLab Staging | | 5,404 KB |
| pro-release | com.example.configlab.pro | 1.2.0-pro | ConfigLab | | **720 KB** |

R8 and resource shrinking cut the release APK by **91 %** (8.1 MB → 0.7 MB). All six can be installed side by side because each has its own application id.

**Signing:** `./gradlew signingReport` shows that the debug variants use the auto-generated `debug.keystore` (alias `AndroidDebugKey`). For this demo the release type uses the debug key too, so CI can publish an installable APK. A real app would use a private upload key kept out of the repository, with Play App Signing.

### 4. "Schema": schemes in Android Studio

Android Studio has no Xcode-style *schemes*. The same job is split between two things:

| Xcode scheme part | Android Studio equivalent |
|---|---|
| Build configuration (Debug/Release) | **Build variant** (Build Variants panel: `freeDebug`, `proRelease`, …) |
| Run action (what to launch, arguments) | **Run/Debug configuration**. Shared ones live in `.run/*.run.xml` and are committed to git |
| Test action | Instrumented-test run configuration, or `./gradlew connectedFreeDebugAndroidTest` |

The repo shares three run configurations:
* **ConfigLab app:** launches the default activity.
* **ConfigLab deep link permissions:** launches through `configlab://open/permissions`.
* **ConfigLab instrumented tests:** runs all of `androidTest`.

### 5. Target devices

| Mechanism | Used here | Effect |
|---|---|---|
| `minSdk` | 24 | Android 7.0+ phones and tablets |
| `<supports-screens>` | small → xlarge, anyDensity | phones, tablets and large screens |
| `android:resizeableActivity="true"` | ✓ | split screen, freeform windows, foldables |
| `<uses-feature touchscreen required=false>` | ✓ | also offered on TVs and Chromebooks without touch |
| `<uses-feature>` for hardware | see below | Play filters out devices that lack a *required* feature |
| `configChanges` | orientation, screenSize… | rotation and resizing are handled without recreating the activity |

The Device tab shows what the app sees on each device: model, ABIs, screen size in dp, smallest width, density, device class and UI mode.

| Build tab (Android 14) | Device tab |
|---|---|
| ![](docs/screenshots/api34_1_build.png) | ![](docs/screenshots/api34_3_device.png) |

---

## Part ii: the manifest

### 6. Permissions

| Permission | Protection | Versions | Why |
|---|---|---|---|
| INTERNET, ACCESS_NETWORK_STATE, VIBRATE | normal | all | granted at install |
| HIGH_SAMPLING_RATE_SENSORS | normal | API 31+ | motion sensors faster than 200 Hz |
| CAMERA, RECORD_AUDIO | **dangerous** | all | camera and microphone |
| ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION | **dangerous** | all | coarse must be requested together with fine |
| ACTIVITY_RECOGNITION | **dangerous** | API 29+ | step counter / detector sensors |
| POST_NOTIFICATIONS | **dangerous** | API 33+ | notifications are opt-in from Android 13 |
| READ_EXTERNAL_STORAGE `maxSdkVersion="32"` | dangerous | up to API 32 | old storage model |
| READ_MEDIA_IMAGES | dangerous | API 33+ | its replacement from Android 13 |

**Measured on the two emulators** (`permissionsAndProtectionLevels` test, straight after install):

| Permission | Android 7.0 | Android 14 |
|---|---|---|
| INTERNET | normal · granted | normal · granted |
| CAMERA, RECORD_AUDIO, location | dangerous · **denied** | dangerous · **denied** |
| HIGH_SAMPLING_RATE_SENSORS | *does not exist* | normal · granted |
| ACTIVITY_RECOGNITION | *does not exist* | dangerous · denied |
| POST_NOTIFICATIONS | *does not exist* (notifications allowed by default) | dangerous · denied |
| READ_EXTERNAL_STORAGE | dangerous · requested | **not requested** (`maxSdkVersion=32`) |
| READ_MEDIA_IMAGES | *does not exist* | dangerous · denied |

* **Runtime request flow:** the Ask / Request all buttons use `ActivityResultContracts.RequestMultiplePermissions`. The UI test taps **Ask** for RECORD_AUDIO, finds the real system dialog with UiAutomator and taps Allow. On Android 7.0 the dialog belongs to `com.android.packageinstaller` (button **ALLOW**). On Android 14 it belongs to `com.android.permissioncontroller` (button **WHILE USING THE APP**). The row then changes to GRANTED.
* **Granted from outside:** a second test grants CAMERA with `pm grant` (like the user toggling it in Settings). Refresh picks it up, and so does returning to the app (the `ON_RESUME` observer).
* **Manifest merging:** the merged manifest also contains `com.example.configlab.free.debug.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. It was not written by us: AndroidX Core adds it through manifest merging. `docs/build-outputs/` and the `results` branch hold the merged manifest of every variant and the merger report, which shows where each line came from.

| Permissions (Android 7.0) | System dialog (Android 7.0) | System dialog (Android 14) | After Allow |
|---|---|---|---|
| ![](docs/screenshots/api24_4_permissions.png) | ![](docs/screenshots/api24_9_system_dialog.png) | ![](docs/screenshots/api34_9_system_dialog.png) | ![](docs/screenshots/api34_10_after_allow.png) |

### 7. Hardware and sensor features

`<uses-feature>` tells Google Play which hardware the app needs.

Asking for a permission silently implies a **required** feature: CAMERA implies `android.hardware.camera`, and ACCESS_FINE_LOCATION implies GPS. Without `required="false"`, phones without that hardware could not install the app at all. Here only the accelerometer and OpenGL ES 2.0 are required.

| Feature | required | Android 14 emulator |
|---|---|---|
| sensor.accelerometer | **yes** | ✓ |
| sensor.gyroscope / compass / light / proximity | no | ✓ |
| sensor.stepcounter | no | ✗ missing. The app must cope, which is why it is optional |
| camera.any / camera, microphone | no | ✓ |
| location / location.gps / location.network | no | ✓ |
| touchscreen | no | ✓ |
| OpenGL ES 2.0 | **yes** | ✓ |

In code, check with `packageManager.hasSystemFeature(...)` before using optional hardware. The Sensors tab lists every `SensorManager` sensor and shows live accelerometer values. The listener is registered only while the tab is visible, via `DisposableEffect`. The test measured |g| ≈ 9.8 m/s² on both emulators.

| Features | Sensors |
|---|---|
| ![](docs/screenshots/api34_5_features.png) | ![](docs/screenshots/api34_6_sensors.png) |

### 8. Other manifest entries

| Entry | Value | Purpose (checked by `manifestApplicationAndActivity` test) |
|---|---|---|
| `android:exported="true"` + MAIN/LAUNCHER | MainActivity | Required since Android 12 for any activity with an intent-filter |
| Deep link intent-filter | `configlab://open/<tab>` | Opens a tab directly. The test starts the app with `configlab://open/manifest` |
| `launchMode="singleTop"` | | A deep link while the app is on top arrives in `onNewIntent` |
| `windowSoftInputMode="adjustResize"` | | Layout shrinks when the keyboard opens |
| `allowBackup` + `dataExtractionRules` (12+) + `fullBackupContent` (6–11) | | What goes to cloud backup / device transfer (secrets excluded) |
| `networkSecurityConfig` + `usesCleartextTraffic="false"` | | HTTPS only. Debug allows HTTP to 10.0.2.2 (measured: true / example.com false) |
| `supportsRtl`, `enableOnBackInvokedCallback` | | RTL layouts, predictive back (13+) |
| `<queries>` | VIEW https, IMAGE_CAPTURE | Package visibility (Android 11+) |
| `<provider>` FileProvider | `${applicationId}.fileprovider` | Share files via `content://`. The placeholder keeps each variant unique |
| `<meta-data API_KEY>` | `${apiKey}` | Per-variant value from Gradle |

| Manifest tab | Opened by the deep link |
|---|---|
| ![](docs/screenshots/api34_7_manifest.png) | ![](docs/screenshots/api24_11_deep_link_manifest.png) |

---

## 9. Tests

| Suite | Where | Tests | Result |
|---|---|---|---|
| `ConfigRulesTest` | JVM | version names, permission version ranges, runtime model, protection levels, device class/density buckets, launch mode/configChanges decoding | 6/6 |
| `ConfigInstrumentedTest` | API 24 + API 34 | BuildConfig/variant values, SDK levels, permissions + protection levels, features, accelerometer data, manifest attributes | 6/6 on each |
| `ConfigUiTest` | API 24 + API 34 | every tab; CAMERA via `pm grant`; real system dialog for RECORD_AUDIO | 3/3 on each |
| `DeepLinkTest` | API 24 + API 34 | `configlab://open/manifest` resolves to MainActivity and opens the Manifest tab | 1/1 on each |

CI also runs `assemble` (all 6 variants), `lintFreeDebug`, `aapt2 dump badging` on every APK and `signingReport`. It publishes all reports, merged manifests and screenshots to the `results` branch, and the two R8-shrunk release APKs to *Releases › latest*.

## 10. How to run

* **Android Studio:** open the folder, pick a variant in *Build Variants*, and use one of the shared run configurations.
* **Command line:**
  * `./gradlew assemble` builds every variant.
  * `./gradlew testFreeDebugUnitTest` runs the JVM tests.
  * `./gradlew connectedFreeDebugAndroidTest` runs the device tests (with an emulator or device connected).
